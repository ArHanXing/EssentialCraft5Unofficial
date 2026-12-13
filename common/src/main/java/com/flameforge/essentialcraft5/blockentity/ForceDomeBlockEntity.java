package com.flameforge.essentialcraft5.blockentity;

import com.flameforge.essentialcraft5.config.ECConfig;
import com.flameforge.essentialcraft5.menu.ForceDomeMenu;
import com.flameforge.essentialcraft5.registry.ECForceDome;
import com.flameforge.essentialcraft5.util.ECProtection;
import com.flameforge.essentialcraft5.util.ForceDomeIndex;
import it.unimi.dsi.fastutil.longs.Long2LongOpenHashMap;
import it.unimi.dsi.fastutil.longs.Long2ObjectMap;
import it.unimi.dsi.fastutil.longs.Long2ObjectOpenHashMap;
import com.google.common.collect.MapMaker;
import net.minecraft.core.BlockPos;
import net.minecraft.core.HolderLookup;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.ListTag;
import net.minecraft.nbt.Tag;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.MobSpawnType;
import net.minecraft.world.entity.player.Inventory;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.inventory.AbstractContainerMenu;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.ChunkPos;
import net.minecraft.world.level.block.state.BlockState;
import net.neoforged.neoforge.common.ModConfigSpec;
import org.jetbrains.annotations.Nullable;

import java.util.ArrayList;
import java.util.Collections;
import java.util.EnumSet;
import java.util.HashSet;
import java.util.Iterator;
import java.util.List;
import java.util.Locale;
import java.util.Set;
import java.util.UUID;

// 只减少刷怪、不动方块。每块区块以主人身份探区块正中、穹顶那一层一次，只拦主人能动的，所以废不掉别人的刷怪塔。
// 已知取舍：结论只代表那一格却拦整根柱子，按立方体划、或边界不和区块对齐的领地可能被罩进一部分。
// 不能动的结论有效期内不重问：不可拦和未确认对拦不拦是同一个结果，提前问只会让领地多发一句「没有权限」。
// 先算后扣，付到的那一秒在索引里多留几刻（刷怪在方块实体 tick 之前），方块实体不 tick 了覆盖也跟着过期。
public class ForceDomeBlockEntity extends MRUBlockEntity {

    public static final class Config {
        public static final List<String> DEFAULT_SPAWN_TYPES = List.of("NATURAL", "CHUNK_GENERATION", "PATROL", "REINFORCEMENT");
        /**
         * {@code spawn_types} 只认这四种（默认全选）。别的写进去也不认：刷怪笼、刷怪蛋、指令本来就承诺不拦；袭击（EVENT）拦了会卡住袭击——
         * Forge 的 coremod 把 {@code Raid.joinRaid} 里的 finalizeSpawn 换成了 FinalizeSpawn 事件，灾厄村民先进了波次名单、再被取消生成，
         * 永远不进世界也不算死，袭击要等到超时；结构（STRUCTURE）刷的是下界门里出来的僵尸猪灵和生成结构时放进去的生物（林地府邸、海底神殿、
         * 女巫小屋……），不归穹顶管
         */
        public static final Set<MobSpawnType> ALLOWED_SPAWN_TYPES = Collections.unmodifiableSet(EnumSet.of(
                MobSpawnType.NATURAL, MobSpawnType.CHUNK_GENERATION, MobSpawnType.PATROL, MobSpawnType.REINFORCEMENT));

        public static ModConfigSpec.BooleanValue enabled;
        public static ModConfigSpec.IntValue radius;
        public static ModConfigSpec.IntValue mruPerTick;
        public static ModConfigSpec.IntValue maxPerOwner;
        public static ModConfigSpec.IntValue claimCacheTicks;
        public static ModConfigSpec.IntValue capacity;
        public static ModConfigSpec.ConfigValue<List<? extends String>> spawnTypes;

        // 配置项每次重读会换一个列表对象，按对象身份认；可能在世界生成线程上读，两个字段都是 volatile
        private static volatile List<? extends String> cachedRaw;
        private static volatile Set<MobSpawnType> cachedTypes = parse(DEFAULT_SPAWN_TYPES);

        private Config() {
        }

        public static void define(ModConfigSpec.Builder builder) {
            builder.push("force_dome");
            enabled = builder.comment("Whether force domes work at all.", "力场穹顶是否工作")
                    .define("enabled", true);
            radius = builder.comment("Horizontal radius (blocks) in which natural monster spawns are stopped; the whole column from bottom to top counts.",
                            "水平半径（格）：这个范围内（整根柱子上下）不再自然刷出敌对生物")
                    .defineInRange("radius", 32, 1, 64);
            mruPerTick = builder.comment("MRU per tick at full load (every covered chunk blockable). Paid one second ahead; less when only some chunks are blockable.",
                            "满负荷（覆盖的区块全部可拦）每刻多少 MRU；每秒预先付一次，只有一部分区块可拦时按比例少扣")
                    .defineInRange("mru_per_tick", 10, 0, 10_000);
            maxPerOwner = builder.comment("How many domes of the same owner work at the same time across the server (the earliest placed ones; only loaded ones count; 0 = no limit).",
                            "同一个主人全服同时有几台穹顶能工作（按放下的先后取最早的几台，只数加载着的；0 = 不限）")
                    .defineInRange("max_per_owner", 4, 0, 1024);
            claimCacheTicks = builder.comment("How long (ticks) the owner's claim check for one chunk is remembered; chunks the owner may not build in are remembered "
                                    + DENIED_CACHE_MULTIPLIER + " times as long. Offline owners' domes keep using unexpired results only.",
                            "以主人身份对一块区块的领地探测结果记多久（刻），动不了的区块记 " + DENIED_CACHE_MULTIPLIER + " 倍长；主人离线时只用没过期的结果")
                    .defineInRange("claim_cache_ticks", 72_000, 200, 1_728_000);
            capacity = builder.comment("MRU capacity.", "MRU 容量")
                    .defineInRange("capacity", 100_000, 1, Integer.MAX_VALUE);
            spawnTypes = builder.comment("Spawn types the dome stops (monsters only). Only NATURAL, CHUNK_GENERATION, PATROL and REINFORCEMENT are accepted "
                                    + "(all four by default); anything else is dropped. Spawners, spawn eggs, commands, raids and bosses are never stopped.",
                            "穹顶拦哪些刷怪类型（只拦敌对生物）：只能从 NATURAL、CHUNK_GENERATION、PATROL、REINFORCEMENT 这四种里选（默认全选），"
                                    + "写别的会被丢掉；刷怪笼、刷怪蛋、指令、袭击、首领永远不拦")
                    .defineListAllowEmpty("spawn_types", DEFAULT_SPAWN_TYPES, Config::validEntry);
            builder.pop();
        }

        public static boolean validEntry(Object entry) {
            return entry instanceof String s && ALLOWED_SPAWN_TYPES.contains(spawnType(s));
        }

        // 任何线程都能调
        public static Set<MobSpawnType> spawnTypes() {
            if (spawnTypes == null) {
                return cachedTypes;
            }
            boolean loaded = ECConfig.spec() != null && ECConfig.spec().isLoaded();
            List<? extends String> raw = loaded ? spawnTypes.get() : spawnTypes.getDefault();
            if (raw != cachedRaw) {
                cachedTypes = parse(raw);
                cachedRaw = raw;
            }
            return cachedTypes;
        }

        @Nullable
        static MobSpawnType spawnType(String name) {
            try {
                return MobSpawnType.valueOf(name.trim().toUpperCase(Locale.ROOT));
            } catch (IllegalArgumentException e) {
                return null;
            }
        }

        // 配置文件被手改、校验没拦住时也不会拦到别的类型
        public static Set<MobSpawnType> parse(List<? extends String> raw) {
            Set<MobSpawnType> types = EnumSet.noneOf(MobSpawnType.class);
            for (String entry : raw) {
                MobSpawnType type = spawnType(entry);
                if (type != null && ALLOWED_SPAWN_TYPES.contains(type)) {
                    types.add(type);
                }
            }
            return Collections.unmodifiableSet(types);
        }
    }

    // 界面按 ordinal 同步，只许在末尾追加
    public enum Status {
        WORKING(0x00FF00),
        DISABLED(0xFF0000),
        NO_OWNER(0xFF0000),
        OWNER_LIMIT(0xFFAA00),
        POWERED(0xFFAA00),
        NO_CLAIM(0xFF0000),
        UNCONFIRMED(0xFFFF00),
        NO_MRU(0xFFFF00);

        private static final Status[] VALUES = values();

        public final int color;

        Status(int color) {
            this.color = color;
        }

        public static Status byId(int id) {
            return id >= 0 && id < VALUES.length ? VALUES[id] : UNCONFIRMED;
        }
    }

    private record Claim(boolean allowed, long at) {
    }

    public static final int SLOT_GEM = 0;
    public static final int SLOTS = 1;
    public static final int EVAL_INTERVAL = 20;
    // 同一刻里刷怪在方块实体 tick 之前
    public static final int PAID_GRACE = 2;
    public static final int MAX_NEW_PROBES = 4;
    public static final int DENIED_CACHE_MULTIPLIER = 6;
    public static final int ALIVE_TICKS = 40;

    public static final String TAG_PLACED = "placed_tick";
    public static final String TAG_CLAIMS = "claims";
    public static final String TAG_CLAIMS_OWNER = "claims_owner";

    // 几个维度的 tick 会同时遍历；弱引用，漏了移除也不会拖住方块实体
    private static final Set<ForceDomeBlockEntity> LOADED = Collections.newSetFromMap(new MapMaker().weakKeys().makeMap());
    private static final Set<Status> CLAIMING = EnumSet.of(Status.WORKING, Status.UNCONFIRMED, Status.NO_MRU);
    private static final Set<Status> TRANSIENT = EnumSet.of(Status.NO_MRU, Status.POWERED, Status.UNCONFIRMED);

    private long placedTick = -1L;
    private final Long2ObjectOpenHashMap<Claim> claims = new Long2ObjectOpenHashMap<>();
    @Nullable
    private UUID claimsOwner;

    private final ForceDomeIndex.Handle handle = new ForceDomeIndex.Handle();
    private volatile Status status = Status.UNCONFIRMED;
    private volatile boolean evaluated;
    private volatile long nextEval;
    private volatile long lastTick = Long.MIN_VALUE;
    private volatile boolean listed;
    private long[] covered = new long[0];
    private int coveredRadius = -1;
    private int blockable;
    private int unconfirmed;
    private int denied;
    // 不存盘：重启后再发一次也无妨，发进度本身不重复
    private boolean awarded;
    private int payments;

    // 测试并行跑，不能用静态覆盖，也不改真配置
    private int radiusForTest = -1;
    private int perOwnerForTest = -1;
    private int mruPerTickForTest = -1;
    private int claimCacheForTest = -1;

    public ForceDomeBlockEntity(BlockPos pos, BlockState state) {
        super(ECForceDome.FORCE_DOME_BE.get(), pos, state, () -> ECConfig.get(Config.capacity), SLOTS);
    }

    public static boolean slotRule(int slot, ItemStack stack) {
        return slot == SLOT_GEM && defaultSlotRule(slot, stack);
    }

    @Override
    public boolean isItemValid(int slot, ItemStack stack) {
        return slotRule(slot, stack);
    }

    @Override
    protected boolean syncInventoryToClient() {
        return false;
    }

    @Override
    protected boolean syncBalanceToClient() {
        return false;
    }

    public int effectiveRadius() {
        return radiusForTest > 0 ? radiusForTest : ECConfig.get(Config.radius);
    }

    public int mruPerTick() {
        return mruPerTickForTest >= 0 ? mruPerTickForTest : ECConfig.get(Config.mruPerTick);
    }

    public int claimCacheTicks() {
        return claimCacheForTest > 0 ? claimCacheForTest : ECConfig.get(Config.claimCacheTicks);
    }

    public long deniedCacheTicks() {
        return (long) claimCacheTicks() * DENIED_CACHE_MULTIPLIER;
    }

    private long validity(Claim claim) {
        return claim.allowed() ? claimCacheTicks() : deniedCacheTicks();
    }

    private int maxPerOwner() {
        return perOwnerForTest >= 0 ? perOwnerForTest : ECConfig.get(Config.maxPerOwner);
    }

    public int costPerSecond() {
        if (covered.length == 0 || blockable <= 0) {
            return 0;
        }
        long full = (long) EVAL_INTERVAL * mruPerTick();
        long cost = (full * blockable + covered.length - 1) / covered.length;
        return (int) Math.min(Integer.MAX_VALUE, cost);
    }

    public int fullCostPerSecond() {
        return (int) Math.min(Integer.MAX_VALUE, (long) EVAL_INTERVAL * mruPerTick());
    }

    public int oneChunkCostPerSecond() {
        if (covered.length == 0) {
            return 0;
        }
        long full = fullCostPerSecond();
        return (int) ((full + covered.length - 1) / covered.length);
    }

    @Override
    public void onLoad() {
        super.onLoad();
        if (level instanceof ServerLevel server) {
            lastTick = server.getGameTime();
            list();
            // 还没判过状态，在名额表里先算占着名额：后放的当场重判（区块重新加载时，更早的这台把名额拿回去）
            claimStarted();
        }
    }

    @Override
    protected void serverTick() {
        if (!(level instanceof ServerLevel server)) {
            return;
        }
        long now = server.getGameTime();
        // 上一刻已经确定占着名额（判过状态、一直在 tick、状态是占名额的那几种）；否则这一刻开始占的话要叫后放的重判
        boolean wasClaiming = evaluated && now - lastTick <= ALIVE_TICKS && CLAIMING.contains(status);
        lastTick = now;
        if (!listed) {
            list();
        }
        if (placedTick < 0) {
            placedTick = now;
            server.blockEntityChanged(worldPosition);
        }
        if (now >= nextEval) {
            evaluate(server, now);
        }
        if (!wasClaiming && claimsSlot()) {
            claimStarted();
        }
    }

    private void evaluate(ServerLevel server, long now) {
        nextEval = now + EVAL_INTERVAL;
        // GameTest 直接调 evaluateNow 时还没走过 serverTick：在名额表里登记、记下「在运转」
        lastTick = Math.max(lastTick, now);
        if (!listed) {
            list();
        }
        status = decide(server, now);
        evaluated = true;
        if (status == Status.WORKING) {
            handle.setPaidUntil(now + EVAL_INTERVAL + PAID_GRACE);
            publish(server, now);
            if (!awarded) {
                ServerPlayer owner = ECProtection.onlineOwner(this);
                if (owner != null) {
                    awarded = true;
                    PlayerPentacleBlockEntity.award(owner, ECForceDome.GUIDE_FORCE_DOME, ECForceDome.GUIDE_CRITERION);
                }
            }
        } else if (TRANSIENT.contains(status)) {
            // 会来回跳的几种（MRU 进账比花费慢、接着红石时钟、离线主人的结论刚过期）：只停付费，covers 当刻就不认；
            // 登记留着，下一秒又工作、区块没变时索引不用整份重建
            handle.setPaidUntil(Long.MIN_VALUE);
        } else {
            ForceDomeIndex.withdraw(handle);
        }
    }

    private Status decide(ServerLevel server, long now) {
        refreshCoverage();
        if (!ECConfig.get(Config.enabled)) {
            count(now);
            return Status.DISABLED;
        }
        UUID owner = ECProtection.actingOwner(this);
        if (owner == null) {
            count(now);
            return Status.NO_OWNER;
        }
        if (!owner.equals(claimsOwner)) {
            claims.clear();
            claimsOwner = owner;
            // 换了主人：替上一个主人登记的覆盖整份撤掉（停付费的状态不撤登记，这里得自己撤）
            ForceDomeIndex.withdraw(handle);
            server.blockEntityChanged(worldPosition);
        }
        if (limitReached(owner, now)) {
            count(now);
            return Status.OWNER_LIMIT;
        }
        if (server.hasNeighborSignal(worldPosition)) {
            count(now);
            return Status.POWERED;
        }
        if (mruPerTick() > 0 && mru.getMRU() < oneChunkCostPerSecond()) {
            // 连一块区块一秒的钱都付不起：不问领地（同饰品封禁场「付不起不探测」）。全被拒的照旧算「没有你能罩的区块」，不占名额
            count(now);
            return blockable == 0 && unconfirmed == 0 ? Status.NO_CLAIM : Status.NO_MRU;
        }
        probe(server, now);
        count(now);
        if (blockable == 0) {
            return unconfirmed == 0 ? Status.NO_CLAIM : Status.UNCONFIRMED;
        }
        int cost = costPerSecond();
        if (mru.getMRU() < cost) {
            return Status.NO_MRU;
        }
        if (cost > 0) {
            mru.extractMRU(cost, true);
        }
        payments++;
        return Status.WORKING;
    }

    // 问不出结论（区块没加载、本刻预算用完）的下次再问，不当成拒绝记下来
    private void probe(ServerLevel server, long now) {
        ServerPlayer online = ECProtection.onlineOwner(this);
        if (online == null) {
            return;
        }
        int cache = claimCacheTicks();
        long refreshAge = cache - cache / 10;
        long deniedCache = deniedCacheTicks();
        int fresh = 0;
        for (long chunk : covered) {
            if (fresh >= MAX_NEW_PROBES) {
                break;
            }
            Claim claim = claims.get(chunk);
            if (claim != null) {
                long age = now - claim.at();
                // 能动的提前重问，一直在线的主人不出空档；不能动的有效期内一律不问：不可拦和未确认对拦不拦是同一个结果，
                // 提前问只会让领地多发一句「没有权限」
                if (age >= 0 && age < (claim.allowed() ? refreshAge : deniedCache)) {
                    continue;
                }
            }
            ECProtection.Verdict verdict = ECProtection.check(online, server, probePos(chunk), this);
            if (verdict == ECProtection.Verdict.UNKNOWN) {
                continue;
            }
            claims.put(chunk, new Claim(verdict == ECProtection.Verdict.ALLOW, now));
            fresh++;
            server.blockEntityChanged(worldPosition);
        }
    }

    private void count(long now) {
        int yes = 0;
        int no = 0;
        int unknown = 0;
        for (long chunk : covered) {
            Claim claim = claims.get(chunk);
            if (claim == null || now - claim.at() < 0 || now - claim.at() >= validity(claim)) {
                unknown++;
            } else if (claim.allowed()) {
                yes++;
            } else {
                no++;
            }
        }
        blockable = yes;
        denied = no;
        unconfirmed = unknown;
    }

    private void publish(ServerLevel server, long now) {
        int cache = claimCacheTicks();
        Long2LongOpenHashMap chunks = new Long2LongOpenHashMap();
        for (long chunk : covered) {
            Claim claim = claims.get(chunk);
            if (claim != null && claim.allowed() && now - claim.at() >= 0 && now - claim.at() < cache) {
                chunks.put(chunk, claim.at() + cache);
            }
        }
        ForceDomeIndex.publish(handle, server.dimension(), worldPosition.getX() + 0.5D, worldPosition.getZ() + 0.5D, effectiveRadius(), chunks);
    }

    // 刷怪点按方块中心算，所以按区块里离穹顶最近的方块中心判
    private void refreshCoverage() {
        int radius = effectiveRadius();
        if (radius == coveredRadius) {
            return;
        }
        coveredRadius = radius;
        double px = worldPosition.getX() + 0.5D;
        double pz = worldPosition.getZ() + 0.5D;
        double radiusSq = (double) radius * radius;
        List<long[]> found = new ArrayList<>();
        for (int cx = (worldPosition.getX() - radius) >> 4; cx <= (worldPosition.getX() + radius) >> 4; cx++) {
            for (int cz = (worldPosition.getZ() - radius) >> 4; cz <= (worldPosition.getZ() + radius) >> 4; cz++) {
                double dx = px - clamp(px, cx * 16 + 0.5D, cx * 16 + 15.5D);
                double dz = pz - clamp(pz, cz * 16 + 0.5D, cz * 16 + 15.5D);
                double distSq = dx * dx + dz * dz;
                if (distSq <= radiusSq) {
                    found.add(new long[] {ChunkPos.asLong(cx, cz), (long) (distSq * 4D)});
                }
            }
        }
        found.sort((a, b) -> Long.compare(a[1], b[1]));
        covered = new long[found.size()];
        for (int i = 0; i < covered.length; i++) {
            covered[i] = found.get(i)[0];
        }
        Set<Long> keep = new HashSet<>();
        for (long chunk : covered) {
            keep.add(chunk);
        }
        if (claims.keySet().removeIf(chunk -> !keep.contains(chunk)) && level != null) {
            level.blockEntityChanged(worldPosition);
        }
    }

    private static double clamp(double value, double min, double max) {
        return value < min ? min : Math.min(value, max);
    }

    public BlockPos probePos(long chunk) {
        return new BlockPos(ChunkPos.getX(chunk) * 16 + 8, worldPosition.getY(), ChunkPos.getZ(chunk) * 16 + 8);
    }

    private boolean limitReached(UUID owner, long now) {
        int max = maxPerOwner();
        if (max <= 0) {
            return false;
        }
        int earlier = 0;
        Iterator<ForceDomeBlockEntity> it = LOADED.iterator();
        while (it.hasNext()) {
            ForceDomeBlockEntity other = it.next();
            if (other.isRemoved() || !(other.level instanceof ServerLevel)) {
                other.listed = false;
                it.remove();
                continue;
            }
            if (other == this || now - other.lastTick > ALIVE_TICKS || !other.claimsSlot()) {
                continue;
            }
            if (placedBefore(other, this) && owner.equals(ECProtection.actingOwner(other))) {
                earlier++;
            }
        }
        return earlier >= max;
    }

    private boolean claimsSlot() {
        return !evaluated || CLAIMING.contains(status);
    }

    // 只在翻转时调：要遍历一次全服表
    private void claimStarted() {
        UUID owner = ECProtection.actingOwner(this);
        if (owner == null) {
            return;
        }
        for (ForceDomeBlockEntity other : LOADED) {
            if (other != this && !other.isRemoved() && other.level instanceof ServerLevel && placedBefore(this, other)
                    && owner.equals(ECProtection.actingOwner(other))) {
                other.nextEval = 0L;
            }
        }
    }

    // 放下时间相同时比坐标 asLong，同地脉凝聚器
    static boolean placedBefore(ForceDomeBlockEntity a, ForceDomeBlockEntity b) {
        long ta = a.placedTick < 0 ? Long.MAX_VALUE : a.placedTick;
        long tb = b.placedTick < 0 ? Long.MAX_VALUE : b.placedTick;
        if (ta != tb) {
            return ta < tb;
        }
        return a.worldPosition.asLong() < b.worldPosition.asLong();
    }

    private void list() {
        LOADED.add(this);
        listed = true;
    }

    private void unlist() {
        if (level != null && !level.isClientSide) {
            if (listed) {
                LOADED.remove(this);
                listed = false;
            }
            ForceDomeIndex.withdraw(handle);
        }
    }

    @Override
    public void setRemoved() {
        unlist();
        super.setRemoved();
    }

    @Override
    public void onChunkUnloaded() {
        unlist();
        super.onChunkUnloaded();
    }

    public static void clearLoaded() {
        for (ForceDomeBlockEntity dome : LOADED) {
            dome.listed = false;
        }
        LOADED.clear();
    }

    // Ctrl+中键复制带着旧时间的也改成现在
    public void markPlaced(long gameTime) {
        placedTick = gameTime;
        nextEval = 0L;
        setChanged();
    }

    public long placedTick() {
        return placedTick;
    }

    public Status status() {
        return status;
    }

    public int blockableChunks() {
        return blockable;
    }

    public int unconfirmedChunks() {
        return unconfirmed;
    }

    public int deniedChunks() {
        return denied;
    }

    public int coveredChunks() {
        return covered.length;
    }

    public long[] coveredChunkKeys() {
        return covered.clone();
    }

    public int publishedChunks() {
        return ForceDomeIndex.publishedChunks(handle);
    }

    public int payments() {
        return payments;
    }

    public boolean isListed() {
        return LOADED.contains(this);
    }

    @Nullable
    public Boolean claimFor(long chunk) {
        Claim claim = claims.get(chunk);
        if (claim == null || level == null) {
            return null;
        }
        long age = level.getGameTime() - claim.at();
        return age >= 0 && age < validity(claim) ? claim.allowed() : null;
    }

    public void evaluateNow() {
        if (level instanceof ServerLevel server) {
            evaluate(server, server.getGameTime());
        }
    }

    public void setRadiusForTest(int radius) {
        radiusForTest = radius;
        nextEval = 0L;
    }

    public void setPerOwnerForTest(int perOwner) {
        perOwnerForTest = perOwner;
        nextEval = 0L;
    }

    public void setMruPerTickForTest(int perTick) {
        mruPerTickForTest = perTick;
        nextEval = 0L;
    }

    public void setClaimCacheForTest(int ticks) {
        claimCacheForTest = ticks;
        nextEval = 0L;
    }

    public void ageClaimsForTest(long ticks) {
        for (Long2ObjectMap.Entry<Claim> entry : claims.long2ObjectEntrySet()) {
            entry.setValue(new Claim(entry.getValue().allowed(), entry.getValue().at() - ticks));
        }
        nextEval = 0L;
    }

    @Override
    protected void saveAdditional(CompoundTag tag, HolderLookup.Provider registries) {
        super.saveAdditional(tag, registries);
        tag.putLong(TAG_PLACED, placedTick);
        if (claimsOwner != null && !claims.isEmpty()) {
            tag.putUUID(TAG_CLAIMS_OWNER, claimsOwner);
            ListTag list = new ListTag();
            for (Long2ObjectMap.Entry<Claim> entry : claims.long2ObjectEntrySet()) {
                CompoundTag one = new CompoundTag();
                one.putLong("c", entry.getLongKey());
                one.putBoolean("a", entry.getValue().allowed());
                one.putLong("t", entry.getValue().at());
                list.add(one);
            }
            tag.put(TAG_CLAIMS, list);
        }
    }

    @Override
    public void loadAdditional(CompoundTag tag, HolderLookup.Provider registries) {
        super.loadAdditional(tag, registries);
        placedTick = tag.contains(TAG_PLACED, Tag.TAG_LONG) ? tag.getLong(TAG_PLACED) : -1L;
        claims.clear();
        claimsOwner = tag.hasUUID(TAG_CLAIMS_OWNER) ? tag.getUUID(TAG_CLAIMS_OWNER) : null;
        if (claimsOwner != null) {
            ListTag list = tag.getList(TAG_CLAIMS, Tag.TAG_COMPOUND);
            for (int i = 0; i < list.size(); i++) {
                CompoundTag one = list.getCompound(i);
                claims.put(one.getLong("c"), new Claim(one.getBoolean("a"), one.getLong("t")));
            }
        }
        coveredRadius = -1;
        nextEval = 0L;
    }

    @Override
    public CompoundTag getUpdateTag(HolderLookup.Provider registries) {
        CompoundTag tag = super.getUpdateTag(registries);
        tag.remove(TAG_PLACED);
        tag.remove(TAG_CLAIMS);
        tag.remove(TAG_CLAIMS_OWNER);
        return tag;
    }

    @Override
    public @Nullable AbstractContainerMenu createMenu(int id, Inventory inventory, Player player) {
        return new ForceDomeMenu(id, inventory, this);
    }
}
