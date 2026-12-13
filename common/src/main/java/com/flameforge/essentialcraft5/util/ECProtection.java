package com.flameforge.essentialcraft5.util;

import com.flameforge.essentialcraft5.EssentialCraft5;
import com.flameforge.essentialcraft5.api.event.ProtectionProbeEvent;
import com.flameforge.essentialcraft5.blockentity.MRUBlockEntity;
import com.flameforge.essentialcraft5.config.ECConfig;
import com.google.common.collect.Lists;
import com.mojang.authlib.GameProfile;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.resources.ResourceKey;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.tags.BlockTags;
import net.minecraft.util.Mth;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.decoration.ArmorStand;
import net.minecraft.world.entity.player.Inventory;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.Explosion;
import net.minecraft.world.level.GameRules;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.gameevent.GameEvent;
import net.minecraft.world.phys.Vec3;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.common.ModConfigSpec;
import net.neoforged.neoforge.common.NeoForge;
import net.neoforged.neoforge.common.util.BlockSnapshot;
import net.neoforged.neoforge.common.util.FakePlayer;
import net.neoforged.neoforge.event.EventHooks;
import net.neoforged.neoforge.event.entity.EntityJoinLevelEvent;
import net.neoforged.neoforge.event.entity.player.PlayerEvent;
import net.neoforged.neoforge.event.level.BlockDropsEvent;
import net.neoforged.neoforge.event.level.BlockEvent;
import net.neoforged.neoforge.event.level.ExplosionEvent;
import net.neoforged.neoforge.event.server.ServerStartingEvent;
import net.neoforged.neoforge.event.server.ServerStoppedEvent;
import net.neoforged.bus.api.EventPriority;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.neoforge.event.tick.ServerTickEvent;
import org.jetbrains.annotations.Nullable;

import java.lang.invoke.MethodHandle;
import java.lang.invoke.MethodHandles;
import java.lang.invoke.MethodType;
import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.Collection;
import java.util.Collections;
import java.util.HashMap;
import java.util.HashSet;
import java.util.IdentityHashMap;
import java.util.List;
import java.util.Map;
import java.util.Queue;
import java.util.Set;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.ConcurrentLinkedQueue;
import java.util.concurrent.atomic.AtomicInteger;
import java.util.function.BooleanSupplier;
import java.util.function.Predicate;

// 权限一律走 NeoForge 标准的 BreakEvent / EntityPlaceEvent，用真玩家（使用者或机器主人真身）发：混合端只转真玩家、带朝向的事件。
// 探测用 BreakEvent 的子类 ProtectionProbeEvent，不用放置事件（日志插件回滚放置会删掉真方块），只对真要动的格子探测。
// 破坏先删、删成功再掉落；不许在另一次破坏过程里调本类的探测和代破坏：混合端破坏事件是全局单槽，外层那格的掉落会被换掉。
// 发事件时主手暂时拿空，免得按主手做事的监听器当成真挖；测试开关是全局的，只许在同一段同步代码里设、断言、置回。
@EventBusSubscriber(modid = EssentialCraft5.MODID)
public final class ECProtection {

    // 每条几十字节，正常用法远到不了
    private static final int CACHE_LIMIT = 65536;
    private static final int SWEEP_INTERVAL = 200;
    // 爆炸按 (4r+2)³ 的范围查实体、再逐个做遮挡射线；本模组的爆炸最大才 3，传大了夹到这里
    public static final float MAX_EXPLOSION_RADIUS = 8F;

    // 混合端给 EventHooks 加了带手的 4 参 onBlockPlace / onMultiBlockPlace，转发时按它报放置用的手和物品；3 参版不设手，会报成主手。
    // 纯 NeoForge 没有这两个重载，找不到时为 null，用 3 参版。
    @Nullable
    private static final MethodHandle PLACE_WITH_HAND = findWithHand("onBlockPlace", BlockSnapshot.class);
    @Nullable
    private static final MethodHandle MULTI_PLACE_WITH_HAND = findWithHand("onMultiBlockPlace", List.class);

    // 值 = 到期的服务器 tick << 1 | 是否允许
    private static final Map<ProbeKey, Long> CACHE = new HashMap<>();
    // 按对象身份区分调用方；每 tick 清空，不会攥着已经没用的方块实体
    private static final Map<Object, int[]> BUDGET = new IdentityHashMap<>();
    // 一名主人放 100 台机器也只能每 tick 发这么多探测事件
    private static final Map<UUID, int[]> PLAYER_BUDGET = new HashMap<>();
    private static final Set<Explosion> SAFE_EXPLOSIONS = ConcurrentHashMap.newKeySet();
    private static final Map<Explosion, Predicate<? super LivingEntity>> SAFE_EXPLOSION_FILTERS = new ConcurrentHashMap<>();
    // Explosion 不再公开伤害源，只能在它自己的 Detonate 里按发起者、中心、半径对上是哪一次。
    // 只记本线程的，嵌套时栈顶是最里层
    private static final ThreadLocal<ArrayDeque<PendingExplosion>> PENDING_EXPLOSIONS = ThreadLocal.withInitial(ArrayDeque::new);
    // 经验改成跟着方块掉落事件走，dropResources 不能再传 dropXp = false，代挖不给经验改在 onNoXpDrops 里清零
    private static final ThreadLocal<BlockPos> NO_XP_DROPS = new ThreadLocal<>();
    private static final Map<UUID, ServerPlayer> ONLINE_OVERRIDES = new HashMap<>();
    private static final ThreadLocal<ArrayDeque<SpawnCollector>> COLLECTORS = ThreadLocal.withInitial(ArrayDeque::new);
    // 为 0 时实体加入事件直接返回，不碰 ThreadLocal
    private static final AtomicInteger openCollectors = new AtomicInteger();
    /** 探测缓存和两张预算表几个维度的 tick 会同时用，读写都在这把锁里；锁里只做表操作，发事件在锁外 */
    private static final Object LOCK = new Object();
    private static int budgetTick = Integer.MIN_VALUE;
    private static int lastSweep;
    /** [0] 探测嵌套层数，[1] 代破坏嵌套层数：问的是「本线程这次调用里」，所以按线程记 */
    private static final ThreadLocal<int[]> DEPTH = ThreadLocal.withInitial(() -> new int[2]);
    /** 主人不在被探测的维度、几个维度又在同时 tick 时，探测攒到服务器 tick 末尾再发（见 {@link #check}） */
    private static final Queue<RemoteProbe> REMOTE_PROBES = new ConcurrentLinkedQueue<>();

    private record RemoteProbe(ServerPlayer player, ServerLevel level, BlockPos pos, ProbeKey key) {
    }

    private ECProtection() {
    }

    // 测试覆盖值只给 GameTest 用，优先于真配置。
    // GameTest 里别用 ConfigValue.set：服务端配置自动存盘，文件监视器后台重读会冲掉刚设的值。
    public static final class Config {
        private static ModConfigSpec.BooleanValue requireOwnerOnline;
        private static ModConfigSpec.IntValue probeCacheTicks;
        private static ModConfigSpec.IntValue maxProbesPerTick;
        private static ModConfigSpec.IntValue maxProbesPerPlayerTick;
        @Nullable
        private static Boolean requireOwnerOnlineOverride;
        @Nullable
        private static Integer maxProbesPerPlayerTickOverride;

        private Config() {
        }

        public static void define(ModConfigSpec.Builder builder) {
            builder.comment("Permission checks: machines and items only change blocks that the player (or the machine's owner) could change themselves.",
                    "权限检查：物品和机器只改动使用者（或机器主人）自己能动的格子").push("protection");
            requireOwnerOnline = builder.comment(
                            "Machines that change the world only work while their owner is online (they check claims as the owner).",
                            "Turn off only on servers without claim plugins: offline owners' machines then skip the check.",
                            "会改动世界的机器只在主人在线时工作（用主人的身份查领地）。只有没装领地插件的服才关：关掉后主人离线时机器不做检查")
                    .define("require_owner_online", true);
            probeCacheTicks = builder.comment("How long (ticks) a permission probe result is remembered per player, dimension and block.",
                            "一次权限探测的结果按（玩家、维度、格子）记多久（刻）")
                    .defineInRange("probe_cache_ticks", 200, 1, 72000);
            maxProbesPerTick = builder.comment("At most this many new permission probes per caller (machine, player) per tick; the rest wait for the next tick.",
                            "每个调用方（机器、玩家）每刻最多新探测几格，其余的下一刻再探")
                    .defineInRange("max_probes_per_tick", 16, 1, 1024);
            maxProbesPerPlayerTick = builder.comment(
                            "At most this many new permission probes per probed player per tick, summed over all their machines and items (cached results don't count).",
                            "Each probe is a real block-break event that claim and logging plugins handle, so one owner with many machines can't flood them.",
                            "同一名被探测的玩家（机器主人、拿物品的玩家）每刻合计最多新探测几格（缓存命中不算）。",
                            "每次探测都是一次真的破坏事件，领地和日志插件都要处理，一个主人放很多台机器也不会刷爆")
                    .defineInRange("max_probes_per_player_tick", 64, 1, 1024);
            builder.pop();
        }

        public static boolean requireOwnerOnline() {
            Boolean override = requireOwnerOnlineOverride;
            if (override != null) {
                return override;
            }
            return requireOwnerOnline == null || ECConfig.get(requireOwnerOnline);
        }

        public static int probeCacheTicks() {
            return probeCacheTicks == null ? 200 : ECConfig.get(probeCacheTicks);
        }

        public static int maxProbesPerTick() {
            return maxProbesPerTick == null ? 16 : ECConfig.get(maxProbesPerTick);
        }

        public static int maxProbesPerPlayerTick() {
            Integer override = maxProbesPerPlayerTickOverride;
            if (override != null) {
                return override;
            }
            return maxProbesPerPlayerTick == null ? 64 : ECConfig.get(maxProbesPerPlayerTick);
        }

        // 全局的：只许在同一段同步代码里设置、断言、置回 null（try / finally），同一批的测试在一个 tick 循环里交替跑
        public static void setRequireOwnerOnlineForTest(@Nullable Boolean value) {
            requireOwnerOnlineOverride = value;
        }

        // 约束同 setRequireOwnerOnlineForTest
        public static void setMaxProbesPerPlayerTickForTest(@Nullable Integer value) {
            maxProbesPerPlayerTickOverride = value == null ? null : Math.max(1, value);
        }

        private static void clearTestOverrides() {
            requireOwnerOnlineOverride = null;
            maxProbesPerPlayerTickOverride = null;
        }
    }

    public enum Verdict {
        ALLOW,
        DENY,
        // 当成这次先不做，不要当成拒绝记下来，下次再问
        UNKNOWN;

        public boolean allowed() {
            return this == ALLOW;
        }
    }

    public enum OwnerState {
        NONE,
        OFFLINE,
        ONLINE
    }

    private record ProbeKey(UUID player, ResourceKey<Level> dimension, long pos) {
    }

    // 只有真玩家的事件会被混合端转给服务端插件，假玩家一律当成没有权限
    public static boolean isRealPlayer(@Nullable Entity entity) {
        return entity instanceof ServerPlayer && !(entity instanceof FakePlayer);
    }

    @Nullable
    public static ServerPlayer onlinePlayer(@Nullable MinecraftServer server, @Nullable UUID id) {
        if (server == null || id == null) {
            return null;
        }
        ServerPlayer override = ONLINE_OVERRIDES.get(id);
        if (override != null) {
            return override;
        }
        ServerPlayer player = server.getPlayerList().getPlayer(id);
        return isRealPlayer(player) ? player : null;
    }

    // 只给 GameTest 和开发自检用，没有指令暴露它
    public static void setOnlineOverride(ServerPlayer player) {
        if (isRealPlayer(player)) {
            ONLINE_OVERRIDES.put(player.getUUID(), player);
        }
    }

    public static void clearOnlineOverride(UUID id) {
        ONLINE_OVERRIDES.remove(id);
    }

    public static void clearOnlineOverrides() {
        ONLINE_OVERRIDES.clear();
    }

    // 以他的身份对这格当前的方块状态发一次探测用的 BreakEvent，另查出生点保护和世界边界。
    // 不查冒险模式：玩家拿物品点方块时原版和 Forge 已经查过；机器用主人身份探测时主人的游戏模式不相干。
    public static boolean canEdit(@Nullable Player player, Level level, BlockPos pos) {
        return check(player, level, pos, player).allowed();
    }

    // 机器传自己，一次要问很多格的物品传一个固定对象
    public static boolean canEdit(@Nullable Player player, Level level, BlockPos pos, Object caller) {
        return check(player, level, pos, caller).allowed();
    }

    // 缓存命中不花预算；调用方或被探测玩家本 tick 的预算用完、区块没加载都返回 UNKNOWN，探测不触发区块加载
    public static Verdict check(@Nullable Player player, Level level, BlockPos pos, @Nullable Object caller) {
        if (!(level instanceof ServerLevel serverLevel) || !isRealPlayer(player)) {
            return Verdict.DENY;
        }
        ServerPlayer serverPlayer = (ServerPlayer) player;
        if (!ECLevels.isFullyLoaded(level, pos)) {
            return Verdict.UNKNOWN;
        }
        if (!level.mayInteract(serverPlayer, pos)) {
            return Verdict.DENY;
        }
        int now = serverLevel.getServer().getTickCount();
        ProbeKey key = new ProbeKey(serverPlayer.getUUID(), level.dimension(), pos.asLong());
        synchronized (LOCK) {
            maintain(now);
            Long cached = CACHE.get(key);
            if (cached != null && (int) (cached >> 1) - now > 0) {
                return (cached & 1L) != 0 ? Verdict.ALLOW : Verdict.DENY;
            }
            int[] used = BUDGET.computeIfAbsent(caller != null ? caller : serverPlayer, c -> new int[1]);
            if (used[0] >= Config.maxProbesPerTick()) {
                return Verdict.UNKNOWN;
            }
            int[] playerUsed = PLAYER_BUDGET.computeIfAbsent(serverPlayer.getUUID(), id -> new int[1]);
            if (playerUsed[0] >= Config.maxProbesPerPlayerTick()) {
                return Verdict.UNKNOWN;
            }
            used[0]++;
            playerUsed[0]++;
        }
        // 探测要拿空主人的主手再放回，主人在别的维度时那边的线程可能同时在动他：先记下，tick 末尾统一问，这次按不知道算
        if (serverPlayer.level() != level && ECTickPhase.parallel()) {
            REMOTE_PROBES.add(new RemoteProbe(serverPlayer, serverLevel, pos.immutable(), key));
            return Verdict.UNKNOWN;
        }
        boolean allowed = probe(serverPlayer, level, pos);
        remember(key, allowed, now);
        return allowed ? Verdict.ALLOW : Verdict.DENY;
    }

    @SubscribeEvent
    public static void onProtectionServerTick(ServerTickEvent.Post event) {
        if (REMOTE_PROBES.isEmpty()) {
            return;
        }
        RemoteProbe pending;
        while ((pending = REMOTE_PROBES.poll()) != null) {
            ServerPlayer player = pending.player();
            ServerLevel level = pending.level();
            if (player.hasDisconnected() || !ECLevels.isFullyLoaded(level, pending.pos())) {
                continue;
            }
            int now = level.getServer().getTickCount();
            synchronized (LOCK) {
                Long cached = CACHE.get(pending.key());
                if (cached != null && (int) (cached >> 1) - now > 0) {
                    continue;
                }
            }
            remember(pending.key(), probe(player, level, pending.pos()), now);
        }
    }

    // 本模组自己的 BreakEvent 监听器靠它区分真破坏和探测；拿得到事件对象的直接判 instanceof ProtectionProbeEvent
    public static boolean isProbing() {
        return DEPTH.get()[0] > 0;
    }

    // 法杖等替玩家挖的不算玩家亲手挖，按挖方块给奖励的监听器（π / ρ 饰品、ο 的掉落 +1）看到它就跳过
    public static boolean isGuardedBreak() {
        return DEPTH.get()[1] > 0;
    }

    public static void forget(UUID player) {
        synchronized (LOCK) {
            CACHE.keySet().removeIf(key -> key.player().equals(player));
        }
    }

    public static void clearCache() {
        synchronized (LOCK) {
            CACHE.clear();
        }
    }

    private static boolean probe(ServerPlayer player, Level level, BlockPos pos) {
        BlockPos target = probeTarget(level, pos);
        int[] depth = DEPTH.get();
        depth[0]++;
        try {
            return !postBreakEvent(player, level, target, level.getBlockState(target), true);
        } finally {
            depth[0]--;
        }
    }

    // 牌子改问上下相邻那格：有的服务端插件把牌子当出售牌登记，收到放行的破坏事件就把它从登记表删掉，而探测并没有真挖。
    // 领地是立体的，上下一格几乎总在同一块领地里；结果照旧按原来那格缓存。
    static BlockPos probeTarget(Level level, BlockPos pos) {
        if (!level.getBlockState(pos).is(BlockTags.ALL_SIGNS)) {
            return pos;
        }
        for (BlockPos candidate : new BlockPos[]{pos.below(), pos.above()}) {
            if (!level.isOutsideBuildHeight(candidate) && !level.getBlockState(candidate).is(BlockTags.ALL_SIGNS)) {
                return candidate;
            }
        }
        return pos;
    }

    // 事件在主手拿空之后才 new（构造器按主手算经验）；finally 里放回原来那个对象，调用方可能还拿着它的引用。
    // 期间被塞进空格子的东西、监听器把玩家弄死时拿开的东西都走 giveOrDrop，别覆盖、别塞进死人的背包。
    private static boolean postBreakEvent(ServerPlayer player, Level level, BlockPos pos, BlockState state, boolean probe) {
        Inventory inventory = player.getInventory();
        int slot = inventory.selected;
        boolean hide = Inventory.isHotbarSlot(slot);
        ItemStack held = hide ? inventory.items.get(slot) : ItemStack.EMPTY;
        boolean aliveBefore = player.isAlive();
        if (hide) {
            inventory.items.set(slot, ItemStack.EMPTY);
        }
        try {
            BlockEvent.BreakEvent event = probe
                    ? new ProtectionProbeEvent(level, pos, state, player)
                    : new BlockEvent.BreakEvent(level, pos, state, player);
            return NeoForge.EVENT_BUS.post(event).isCanceled();
        } finally {
            if (hide) {
                ItemStack intruder = inventory.items.get(slot);
                if (aliveBefore && !player.isAlive() && !level.getGameRules().getBoolean(GameRules.RULE_KEEPINVENTORY)) {
                    inventory.items.set(slot, ItemStack.EMPTY);
                    ECItemEntities.giveOrDrop(player, held);
                } else {
                    inventory.items.set(slot, held);
                }
                ECItemEntities.giveOrDrop(player, intruder);
            }
        }
    }

    private static void remember(ProbeKey key, boolean allowed, int now) {
        int expiry = now + Config.probeCacheTicks();
        synchronized (LOCK) {
            CACHE.put(key, ((long) expiry << 1) | (allowed ? 1L : 0L));
        }
    }

    // 破坏事件的结论和探测是一回事
    private static void remember(ServerPlayer player, ServerLevel level, BlockPos pos, boolean allowed) {
        int now = level.getServer().getTickCount();
        synchronized (LOCK) {
            maintain(now);
        }
        remember(new ProbeKey(player.getUUID(), level.dimension(), pos.asLong()), allowed, now);
    }

    // 调用方要拿着 LOCK
    private static void maintain(int now) {
        if (now != budgetTick) {
            BUDGET.clear();
            PLAYER_BUDGET.clear();
            budgetTick = now;
        }
        if (now - lastSweep >= SWEEP_INTERVAL || CACHE.size() > CACHE_LIMIT) {
            lastSweep = now;
            CACHE.values().removeIf(value -> (int) (value >> 1) - now <= 0);
            if (CACHE.size() > CACHE_LIMIT) {
                EssentialCraft5.LOGGER.warn("权限探测缓存超过 {} 条，整个清空", CACHE_LIMIT);
                CACHE.clear();
            }
        }
    }

    public static boolean placeGuarded(@Nullable Player player, Level level, BlockPos pos, BlockState newState, Direction face) {
        return placeGuarded(player, level, pos, newState, face, null, Block.UPDATE_ALL);
    }

    // 照 CommonHooks.onPlaceItemIntoWorld：开快照捕获改方块，发一次带朝向的放置事件，被拒按快照倒序还原，放行才补 onPlace 和通知。
    // 在 useOn 的捕获里调也行：外层捕获的开关和列表先存起来、做完原样放回，外层事件被拒时这格不会被撤回。
    // 这格是带方块实体的另一种方块时不许换：onRemove 先掉出容器内容，被拒还原又放回 = 复制；要换先 breakGuarded。
    // face 不能为 null，混合端没有朝向就不转给插件；hand 传 null 时混合端报主手，手里拿着施法物品的（创世神之杖）传另一只手。
    public static boolean placeGuarded(@Nullable Player player, Level level, BlockPos pos, BlockState newState, Direction face,
                                       @Nullable InteractionHand hand, int flags) {
        if (level.isClientSide || !isRealPlayer(player) || !ECLevels.isFullyLoaded(level, pos) || !level.mayInteract(player, pos)) {
            return false;
        }
        BlockState old = level.getBlockState(pos);
        if (old.hasBlockEntity() && !old.is(newState.getBlock())) {
            return false;
        }
        // 整个流程都要暂停外层捕获，还原和补 onPlace、通知里也会 setBlock：被外层收进去的话 CommonHooks 事后再发一次放置事件，
        // 被拒的格子按外层快照又变回被拒的改动。
        boolean outerCapture = level.captureBlockSnapshots;
        level.captureBlockSnapshots = false;
        try {
            List<BlockSnapshot> snapshots = captureSetBlock(level, pos, newState, flags);
            if (snapshots.isEmpty()) {
                return false;
            }
            if (postPlaceEvent(player, snapshots, face, hand)) {
                restore(level, snapshots);
                return false;
            }
            commit(level, snapshots);
            return true;
        } finally {
            level.captureBlockSnapshots = outerCapture;
        }
    }

    // 放行才删方块，删成功以后按删之前的状态和方块实体算掉落：混合端的 destroyBlock 可能被插件取消，先掉落就白送一份。
    // 执行期间暂停外层捕获，不然删方块被 useOn 的捕获撤回，掉落留下、方块回来 = 复制。不给经验，原作的机器和法杖都不给。
    // 玩家拿着工具挖（要算耐久、附魔、经验）的用 serverPlayer.gameMode.destroyBlock(pos)；不要在另一次破坏过程里调。
    public static boolean breakGuarded(@Nullable Player player, Level level, BlockPos pos, ItemStack tool, boolean drops) {
        if (!(level instanceof ServerLevel serverLevel) || !isRealPlayer(player)) {
            return false;
        }
        return destroy((ServerPlayer) player, serverLevel, pos, tool, drops ? DropMode.SPAWN : DropMode.NONE, false) != null;
    }

    // 不调 spawnAfterBreak：不出蠹虫、不给经验
    @Nullable
    public static List<ItemStack> harvestGuarded(@Nullable Player player, Level level, BlockPos pos, ItemStack tool) {
        return harvestGuarded(player, level, pos, tool, false);
    }

    // 不调 destroyBlock：它每格发 levelEvent 2001，64 格内每个客户端生成 64 个粒子，一刻几十格就掉帧；效果由调用方挑几格补发。
    // 不写探测缓存：批量调用方不会回头再问，写进去只会撑满缓存，超上限整表清空时机器的结论也跟着没了。
    @Nullable
    public static List<ItemStack> harvestGuarded(@Nullable Player player, Level level, BlockPos pos, ItemStack tool, boolean batch) {
        if (!(level instanceof ServerLevel serverLevel) || !isRealPlayer(player)) {
            return null;
        }
        return destroy((ServerPlayer) player, serverLevel, pos, tool, DropMode.COLLECT, batch);
    }

    private enum DropMode {
        NONE,
        SPAWN,
        COLLECT
    }

    @Nullable
    private static List<ItemStack> destroy(ServerPlayer player, ServerLevel level, BlockPos pos, ItemStack tool, DropMode mode, boolean batch) {
        if (!ECLevels.isFullyLoaded(level, pos) || !level.mayInteract(player, pos)) {
            return null;
        }
        BlockState state = level.getBlockState(pos);
        if (state.isAir() || state.getDestroySpeed(level, pos) < 0) {
            return null;
        }
        int[] depth = DEPTH.get();
        depth[1]++;
        try {
            boolean denied = postBreakEvent(player, level, pos, state, false);
            if (!batch) {
                remember(player, level, pos, !denied);
            }
            if (denied) {
                return null;
            }
            if (level.getBlockState(pos) != state) {
                // 破坏事件的监听器改了这一格：要挖的已经不是问过的那个方块，不挖
                return null;
            }
            BlockEntity blockEntity = state.hasBlockEntity() ? level.getBlockEntity(pos) : null;
            boolean capturing = level.captureBlockSnapshots;
            level.captureBlockSnapshots = false;
            try {
                // 实体传玩家：混合端按它发可取消的销毁事件，拦截插件认的是这名玩家。
                // 批量时不走 destroyBlock，也就不发这个事件。
                boolean removed = batch ? removeQuietly(level, pos, state, player) : level.destroyBlock(pos, false, player);
                if (!removed) {
                    return null;
                }
                List<ItemStack> result = new ArrayList<>();
                if (mode == DropMode.SPAWN) {
                    // 删之后再用删之前的状态和方块实体算（同原版 ServerPlayerGameMode.destroyBlock 先删后 playerDestroy）；容器 onRemove 已经把内容撒出来了
                    BlockPos outerNoXp = NO_XP_DROPS.get();
                    NO_XP_DROPS.set(pos);
                    try {
                        Block.dropResources(state, level, pos, blockEntity, player, tool);
                    } finally {
                        NO_XP_DROPS.set(outerNoXp);
                    }
                } else if (mode == DropMode.COLLECT && level.getGameRules().getBoolean(GameRules.RULE_DOBLOCKDROPS)) {
                    result.addAll(Block.getDrops(state, level, pos, blockEntity, null, tool));
                }
                return result;
            } finally {
                level.captureBlockSnapshots = capturing;
            }
        } finally {
            depth[1]--;
        }
    }

    // 不发 levelEvent 2001（破碎粒子和声音），效果由调用方补发；BLOCK_DESTROY 游戏事件照发，幽匿感测体照样听得到
    private static boolean removeQuietly(ServerLevel level, BlockPos pos, BlockState state, ServerPlayer player) {
        if (!level.setBlock(pos, level.getFluidState(pos).createLegacyBlock(), Block.UPDATE_ALL)) {
            return false;
        }
        level.gameEvent(GameEvent.BLOCK_DESTROY, pos, GameEvent.Context.of(player, state));
        return true;
    }

    /**
     * 暂停外层的方块快照捕获执行 action（MagicalLanternItem.placePermanent 的写法）。
     * 在 useOn 里自己发事件、自己决定成败的改动用它包起来，免得 CommonHooks 事后再发一次事件、被拒时连你已经扣过费的改动一起撤回。
     * placeGuarded / breakGuarded / captureGuarded 内部已经处理，不用再包。
     */
    public static void withoutCapture(Level level, Runnable action) {
        boolean capturing = level.captureBlockSnapshots;
        level.captureBlockSnapshots = false;
        try {
            action.run();
        } finally {
            level.captureBlockSnapshots = capturing;
        }
    }

    private static List<BlockSnapshot> captureSetBlock(Level level, BlockPos pos, BlockState state, int flags) {
        boolean outerCapture = level.captureBlockSnapshots;
        ArrayList<BlockSnapshot> shared = level.capturedBlockSnapshots;
        List<BlockSnapshot> outer = shared.isEmpty() ? List.of() : new ArrayList<>(shared);
        shared.clear();
        level.captureBlockSnapshots = true;
        try {
            level.setBlock(pos, state, flags);
            return new ArrayList<>(shared);
        } finally {
            level.captureBlockSnapshots = outerCapture;
            shared.clear();
            shared.addAll(outer);
        }
    }

    @SubscribeEvent(priority = EventPriority.LOWEST)
    public static void onNoXpDrops(BlockDropsEvent event) {
        BlockPos pos = NO_XP_DROPS.get();
        if (pos != null && pos.equals(event.getPos())) {
            event.setDroppedExperience(0);
        }
    }

    // 还原期间不掉落、不被任何捕获收进去，同 CommonHooks
    private static void restore(Level level, List<BlockSnapshot> snapshots) {
        if (snapshots.isEmpty()) {
            return;
        }
        boolean capturing = level.captureBlockSnapshots;
        boolean restoring = level.restoringBlockSnapshots;
        level.captureBlockSnapshots = false;
        level.restoringBlockSnapshots = true;
        try {
            for (BlockSnapshot snapshot : Lists.reverse(snapshots)) {
                snapshot.restore(snapshot.getFlags() | Block.UPDATE_CLIENTS);
            }
        } finally {
            level.restoringBlockSnapshots = restoring;
            level.captureBlockSnapshots = capturing;
        }
    }

    private static void commit(Level level, List<BlockSnapshot> snapshots) {
        for (BlockSnapshot snapshot : snapshots) {
            BlockPos at = snapshot.getPos();
            BlockState replaced = snapshot.getState();
            BlockState placed = level.getBlockState(at);
            placed.onPlace(level, at, replaced, false);
            level.markAndNotifyBlock(at, level.getChunkAt(at), replaced, placed, snapshot.getFlags(), 512);
        }
    }

    private static boolean postPlaceEvent(Player player, List<BlockSnapshot> snapshots, Direction face, @Nullable InteractionHand hand) {
        boolean multi = snapshots.size() > 1;
        MethodHandle withHand = multi ? MULTI_PLACE_WITH_HAND : PLACE_WITH_HAND;
        if (hand != null && withHand != null) {
            try {
                return (boolean) withHand.invoke((Entity) player, multi ? snapshots : snapshots.get(0), face, hand);
            } catch (RuntimeException | Error e) {
                throw e;
            } catch (Throwable e) {
                throw new IllegalStateException(e);
            }
        }
        return multi ? EventHooks.onMultiBlockPlace(player, snapshots, face)
                : EventHooks.onBlockPlace(player, snapshots.get(0), face);
    }

    @Nullable
    private static MethodHandle findWithHand(String name, Class<?> snapshotType) {
        try {
            return MethodHandles.publicLookup().findStatic(EventHooks.class, name,
                            MethodType.methodType(boolean.class, Entity.class, snapshotType, Direction.class, InteractionHand.class))
                    .asType(MethodType.methodType(boolean.class, Entity.class, Object.class, Direction.class, InteractionHand.class));
        } catch (NoSuchMethodException | IllegalAccessException e) {
            return null;
        }
    }

    // 出生点保护照 DedicatedServer.isUnderSpawnProtection、把主人当非 OP 算：不知道离线的人是不是 OP，宁严勿松。
    // 单人（整合服）没有出生点保护。
    private static boolean mayInteractOffline(ServerLevel level, BlockPos pos) {
        if (!level.getWorldBorder().isWithinBounds(pos)) {
            return false;
        }
        MinecraftServer server = level.getServer();
        int radius = server.getSpawnProtectionRadius();
        if (!server.isDedicatedServer() || level.dimension() != Level.OVERWORLD || radius <= 0 || server.getPlayerList().getOps().isEmpty()) {
            return true;
        }
        BlockPos spawn = level.getSharedSpawnPos();
        return Math.max(Math.abs(pos.getX() - spawn.getX()), Math.abs(pos.getZ() - spawn.getZ())) > radius;
    }

    public static CaptureResult captureGuarded(@Nullable ServerPlayer owner, Level level, Direction face, Collection<BlockPos> beGuard,
                                               BooleanSupplier action) {
        return captureGuarded(owner, level, face, beGuard, action, null);
    }

    // 整段捕获一段不知道会改哪些方块的代码，以 owner 真身发一次放置事件，被拒全部还原；action 抛异常也照被拒还原再抛出。
    // action 里又调 ItemStack.useOn 时 CommonHooks 会关掉捕获、清空快照列表：按被打断处理，照被拒还原，refundSafe = false。
    // 被拒时 beGuard 的格子整个换回使用前的方块实体：快照是 setBlock 那一刻拍的，唱片机这类先改方块实体的按快照还原再退物品 = 复制。
    // owner 为 null 时不发事件直接放行；开着 require_owner_online 时不跑 action，返回 DENIED。
    public static CaptureResult captureGuarded(@Nullable ServerPlayer owner, Level level, Direction face, Collection<BlockPos> beGuard,
                                               BooleanSupplier action, @Nullable Predicate<? super Entity> forbiddenSpawn) {
        if (!(level instanceof ServerLevel serverLevel) || (owner == null ? Config.requireOwnerOnline() : !isRealPlayer(owner))) {
            return new CaptureResult(CaptureResult.Outcome.DENIED, true, false, List.of());
        }
        BlockEntityBackup backup = BlockEntityBackup.of(level, beGuard);
        boolean outerCapture = level.captureBlockSnapshots;
        ArrayList<BlockSnapshot> shared = level.capturedBlockSnapshots;
        List<BlockSnapshot> outer = shared.isEmpty() ? List.of() : new ArrayList<>(shared);
        shared.clear();
        try (SpawnCollector spawns = collectSpawns(level)) {
            List<BlockSnapshot> captured;
            boolean interrupted;
            boolean acted = false;
            Throwable failure = null;
            level.captureBlockSnapshots = true;
            try {
                acted = action.getAsBoolean();
            } catch (RuntimeException | Error e) {
                failure = e;
            } finally {
                // 捕获还开着、列表还是原来那个对象，才说明 action 里的改动全被收进来了
                ArrayList<BlockSnapshot> current = level.capturedBlockSnapshots;
                interrupted = !level.captureBlockSnapshots || current != shared;
                captured = new ArrayList<>(shared);
                if (current != shared) {
                    captured.addAll(current);
                    level.capturedBlockSnapshots = shared;
                }
                // 判定、发事件、还原期间都关着捕获（外层的开关在最外面的 finally 放回），外层列表原样放回
                level.captureBlockSnapshots = false;
                shared.clear();
                shared.addAll(outer);
            }
            if (failure != null) {
                rollback(level, captured, backup, spawns);
                if (failure instanceof RuntimeException runtime) {
                    throw runtime;
                }
                throw (Error) failure;
            }
            if (interrupted) {
                EssentialCraft5.LOGGER.warn("[权限] {} 的整段捕获被打断（期间又走了一次物品放置捕获或快照列表被换掉），已尽量还原 {} 处改动，物品不退回；维度 {}，格子 {}",
                        owner == null ? "离线主人" : owner.getGameProfile().getName(), captured.size(), level.dimension().location(), beGuard);
                rollback(level, captured, backup, spawns);
                return new CaptureResult(CaptureResult.Outcome.INTERRUPTED, false, acted, List.of());
            }
            boolean denied = forbiddenSpawn != null && spawns.alive().stream().anyMatch(forbiddenSpawn);
            if (captured.isEmpty() && !denied) {
                return new CaptureResult(CaptureResult.Outcome.NO_CHANGE, true, acted, spawns.alive());
            }
            if (!denied) {
                for (BlockSnapshot snapshot : captured) {
                    BlockPos at = snapshot.getPos();
                    if (!(owner != null ? level.mayInteract(owner, at) : mayInteractOffline(serverLevel, at))) {
                        denied = true;
                        break;
                    }
                }
            }
            if (!denied && owner != null) {
                denied = postPlaceEvent(owner, captured, face, null);
            }
            if (denied) {
                boolean clean = rollback(level, captured, backup, spawns);
                for (BlockSnapshot snapshot : captured) {
                    if (snapshot.getTag() != null && !backup.covers(snapshot.getPos())) {
                        clean = false;
                        break;
                    }
                }
                return new CaptureResult(CaptureResult.Outcome.DENIED, clean, acted, List.of());
            }
            commit(level, captured);
            return new CaptureResult(CaptureResult.Outcome.ALLOWED, true, acted, spawns.alive());
        } finally {
            level.captureBlockSnapshots = outerCapture;
        }
    }

    private static boolean rollback(Level level, List<BlockSnapshot> captured, BlockEntityBackup backup, SpawnCollector spawns) {
        restore(level, captured);
        boolean clean = backup.restore();
        spawns.discardAll();
        return clean;
    }

    // 调用方只在 rejected() 且 refundSafe() 时按使用前的副本退回物品
    public static final class CaptureResult {
        public enum Outcome {
            NO_CHANGE,
            ALLOWED,
            DENIED,
            INTERRUPTED
        }

        private final Outcome outcome;
        private final boolean refundSafe;
        private final boolean acted;
        private final List<Entity> spawned;

        CaptureResult(Outcome outcome, boolean refundSafe, boolean acted, List<Entity> spawned) {
            this.outcome = outcome;
            this.refundSafe = refundSafe;
            this.acted = acted;
            this.spawned = spawned;
        }

        public Outcome outcome() {
            return outcome;
        }

        public boolean is(Outcome value) {
            return outcome == value;
        }

        public boolean rejected() {
            return outcome == Outcome.DENIED || outcome == Outcome.INTERRUPTED;
        }

        // 世界（含 beGuard 的方块实体）确定还原成使用前的样子才为 true
        public boolean refundSafe() {
            return refundSafe;
        }

        public boolean acted() {
            return acted;
        }

        public List<Entity> spawned() {
            return spawned;
        }

        @Override
        public String toString() {
            return outcome + (refundSafe ? "" : "(不可退回)");
        }
    }

    // 只在服务端线程上用，可以嵌套。经验球合并进已有的球（ExperienceOrb.award）不经过加入事件，收不到
    public static SpawnCollector collectSpawns(Level level) {
        SpawnCollector collector = new SpawnCollector(level);
        COLLECTORS.get().push(collector);
        openCollectors.incrementAndGet();
        return collector;
    }

    public static final class SpawnCollector implements AutoCloseable {
        private final Level level;
        private final List<Entity> spawned = new ArrayList<>();
        private boolean closed;

        private SpawnCollector(Level level) {
            this.level = level;
        }

        public List<Entity> spawned() {
            return Collections.unmodifiableList(spawned);
        }

        public List<Entity> alive() {
            List<Entity> alive = new ArrayList<>(spawned.size());
            for (Entity entity : spawned) {
                if (!entity.isRemoved()) {
                    alive.add(entity);
                }
            }
            return alive;
        }

        public int discardAll() {
            int count = 0;
            for (Entity entity : spawned) {
                if (!entity.isRemoved()) {
                    entity.discard();
                    count++;
                }
            }
            return count;
        }

        @Override
        public void close() {
            if (closed) {
                return;
            }
            closed = true;
            COLLECTORS.get().remove(this);
            openCollectors.decrementAndGet();
        }
    }

    // 最后处理：被别的监听器取消的没加入，不记
    @SubscribeEvent(priority = EventPriority.LOWEST)
    public static void onCaptureEntityJoin(EntityJoinLevelEvent event) {
        if (openCollectors.get() <= 0 || event.loadedFromDisk() || event.getLevel().isClientSide()) {
            return;
        }
        for (SpawnCollector collector : COLLECTORS.get()) {
            if (collector.level == event.getLevel()) {
                collector.spawned.add(event.getEntity());
            }
        }
    }

    // 放置快照在 setBlock 那一刻才拍方块实体数据，雕纹书架、唱片机、讲台这类先改方块实体再 setBlock 的，按快照还原后还留着刚放进去的东西。
    // 不用 load 覆盖：唱片机的 load 在数据里没有唱片时不清空；按旧数据新建一个方块实体整个换上，数据没变的格子不换。
    public static final class BlockEntityBackup {
        private final Level level;
        private final List<Entry> entries;

        private record Entry(BlockPos pos, BlockState state, @Nullable CompoundTag data) {
        }

        private BlockEntityBackup(Level level, List<Entry> entries) {
            this.level = level;
            this.entries = entries;
        }

        public static BlockEntityBackup of(Level level, Collection<BlockPos> cells) {
            List<Entry> entries = new ArrayList<>(cells.size());
            Set<BlockPos> seen = new HashSet<>();
            for (BlockPos cell : cells) {
                BlockPos pos = cell.immutable();
                if (!seen.add(pos) || !ECLevels.isFullyLoaded(level, pos)) {
                    continue;
                }
                BlockState state = level.getBlockState(pos);
                BlockEntity blockEntity = state.hasBlockEntity() ? level.getBlockEntity(pos) : null;
                entries.add(new Entry(pos, state, blockEntity == null ? null : blockEntity.saveWithFullMetadata(level.registryAccess())));
            }
            return new BlockEntityBackup(level, entries);
        }

        public boolean covers(BlockPos pos) {
            for (Entry entry : entries) {
                if (entry.pos().equals(pos)) {
                    return true;
                }
            }
            return false;
        }

        // 返回 false 时有格子对不上（有没被还原的改动），调用方别退回物品
        public boolean restore() {
            boolean clean = true;
            for (Entry entry : entries) {
                BlockPos pos = entry.pos();
                if (!ECLevels.isFullyLoaded(level, pos) || level.getBlockState(pos) != entry.state()) {
                    clean = false;
                    continue;
                }
                CompoundTag data = entry.data();
                if (data == null) {
                    continue;
                }
                BlockEntity current = level.getBlockEntity(pos);
                if (current != null && data.equals(current.saveWithFullMetadata(level.registryAccess()))) {
                    continue;
                }
                BlockEntity fresh = BlockEntity.loadStatic(pos, entry.state(), data, level.registryAccess());
                if (fresh == null) {
                    clean = false;
                    continue;
                }
                level.setBlockEntity(fresh);
                fresh.setChanged();
                level.sendBlockUpdated(pos, entry.state(), entry.state(), Block.UPDATE_ALL);
            }
            return clean;
        }
    }

    // source 为 null 时用 attacker 顶上：两个都是 null 的爆炸在插件眼里只是方块爆炸，PvP 和领地规则管不到。
    // 原版爆炸不伤 source，顶上以后 attacker 本人不会被炸到，自己炸自己要按原版公式另补（CorruptionBehaviors.selfBlast）。
    @Nullable
    public static Explosion safeExplode(Level level, @Nullable Entity source, @Nullable Entity attacker, Vec3 pos, float radius) {
        if (level.isClientSide) {
            return null;
        }
        Entity exploder = source != null ? source : attacker;
        return explodeMarked(level, exploder, level.damageSources().explosion(exploder, attacker), pos, radius);
    }

    @Nullable
    public static Explosion safeExplode(Level level, @Nullable Entity source, @Nullable Entity attacker, BlockPos pos, float radius) {
        return safeExplode(level, source, attacker, Vec3.atCenterOf(pos), radius);
    }

    // 复制一份新的伤害源用来认这次爆炸，传进来的实例不会被记下；伤害源最好带攻击者
    @Nullable
    public static Explosion safeExplode(Level level, @Nullable Entity source, DamageSource damage, Vec3 pos, float radius) {
        if (level.isClientSide) {
            return null;
        }
        return safeExplode(level, source, damage, pos, radius, null);
    }

    // 剔除在 ExplosionEvent.Detonate 里最先做，原版随后只对剩下的实体算伤害和击退，被剔除的连击退也没有
    @Nullable
    public static Explosion safeExplode(Level level, @Nullable Entity source, DamageSource damage, Vec3 pos, float radius,
                                        @Nullable Predicate<? super LivingEntity> affects) {
        if (level.isClientSide) {
            return null;
        }
        Entity exploder = source != null ? source : damage.getEntity();
        DamageSource copy = new DamageSource(damage.typeHolder(), damage.getDirectEntity(), damage.getEntity(), damage.sourcePositionRaw());
        return explodeMarked(level, exploder, copy, pos, radius, affects);
    }

    public static boolean isSafeExplosion(Explosion explosion) {
        if (SAFE_EXPLOSIONS.contains(explosion)) {
            return true;
        }
        PendingExplosion pending = PENDING_EXPLOSIONS.get().peek();
        if (pending == null || pending.bound != null || !pending.matches(explosion)) {
            return false;
        }
        pending.bound = explosion;
        SAFE_EXPLOSIONS.add(explosion);
        if (pending.affects != null) {
            SAFE_EXPLOSION_FILTERS.put(explosion, pending.affects);
        }
        return true;
    }

    private static final class PendingExplosion {
        @Nullable
        final Entity exploder;
        final Vec3 center;
        final float radius;
        @Nullable
        final Predicate<? super LivingEntity> affects;
        @Nullable
        Explosion bound;

        PendingExplosion(@Nullable Entity exploder, Vec3 center, float radius, @Nullable Predicate<? super LivingEntity> affects) {
            this.exploder = exploder;
            this.center = center;
            this.radius = radius;
            this.affects = affects;
        }

        boolean matches(Explosion explosion) {
            Vec3 at = explosion.center();
            return explosion.getDirectSourceEntity() == exploder && explosion.radius() == radius
                    && at.x == center.x && at.y == center.y && at.z == center.z;
        }
    }

    private static Explosion explodeMarked(Level level, @Nullable Entity exploder, DamageSource damage, Vec3 pos, float radius) {
        return explodeMarked(level, exploder, damage, pos, radius, null);
    }

    private static Explosion explodeMarked(Level level, @Nullable Entity exploder, DamageSource damage, Vec3 pos, float radius,
                                           @Nullable Predicate<? super LivingEntity> affects) {
        float clamped = Mth.clamp(radius, 0F, MAX_EXPLOSION_RADIUS);
        PendingExplosion pending = new PendingExplosion(exploder, new Vec3(pos.x, pos.y, pos.z), clamped, affects);
        ArrayDeque<PendingExplosion> stack = PENDING_EXPLOSIONS.get();
        stack.push(pending);
        try {
            // NONE → BlockInteraction.KEEP；fire = false。ServerLevel.explode 在 KEEP 时还会清空受影响方块再发包
            return level.explode(exploder, damage, null, pos.x, pos.y, pos.z, clamped, false, Level.ExplosionInteraction.NONE);
        } finally {
            stack.remove(pending);
            if (pending.bound != null) {
                SAFE_EXPLOSIONS.remove(pending.bound);
                SAFE_EXPLOSION_FILTERS.remove(pending.bound);
            }
        }
    }

    /** 最先处理：后面的监听器（含本模组富集仓的外壳复查）看到的已经是剔除后的列表 */
    @SubscribeEvent(priority = EventPriority.HIGHEST)
    public static void onDetonate(ExplosionEvent.Detonate event) {
        if (!isSafeExplosion(event.getExplosion())) {
            return;
        }
        event.getAffectedBlocks().clear();
        event.getAffectedEntities().removeIf(ECProtection::isScenery);
        Predicate<? super LivingEntity> affects = SAFE_EXPLOSION_FILTERS.get(event.getExplosion());
        if (affects != null) {
            event.getAffectedEntities().removeIf(e -> e instanceof LivingEntity living && !affects.test(living));
        }
    }

    // 盔甲架虽然是 LivingEntity 也算
    private static boolean isScenery(Entity entity) {
        return !(entity instanceof LivingEntity) || entity instanceof ArmorStand;
    }

    // 放置者不是真玩家就清空：物品带着 BlockEntityTag 被假玩家放下时不继承原来的主人
    public static void recordOwner(MRUBlockEntity machine, @Nullable Entity placer) {
        if (isRealPlayer(placer)) {
            ServerPlayer player = (ServerPlayer) placer;
            machine.setOwner(player.getUUID(), player.getGameProfile().getName());
        } else {
            machine.setOwner(null, "");
        }
    }

    // 单人里算房主的不改这里，要实际替谁干活用 actingOwner
    @Nullable
    public static UUID owner(MRUBlockEntity machine) {
        return machine.getOwner();
    }

    public static String ownerName(MRUBlockEntity machine) {
        UUID id = machine.getOwner();
        if (id == null) {
            ServerPlayer host = singleplayerHost(machine);
            return host == null ? "" : host.getGameProfile().getName();
        }
        MinecraftServer server = serverOf(machine);
        if (isSoloWorld(server) && onlinePlayer(server, id) == null) {
            ServerPlayer host = singleplayerHost(server);
            if (host != null) {
                return host.getGameProfile().getName();
            }
        }
        return machine.getOwnerName();
    }

    // 没记主人时单人里算房主的；没开局域网的单人里记下的主人不在线也算房主的（服务器存档拿到单人里玩、离线账号改了名），
    // 那里除了房主不可能有别人上线，按记下的人算机器就永远停着。专用服、开了局域网的单人不变。
    @Nullable
    public static UUID actingOwner(MRUBlockEntity machine) {
        UUID id = machine.getOwner();
        MinecraftServer server = serverOf(machine);
        if (id != null) {
            if (isSoloWorld(server) && onlinePlayer(server, id) == null) {
                return server.getSingleplayerProfile().getId();
            }
            return id;
        }
        GameProfile host = server == null || server.isDedicatedServer() ? null : server.getSingleplayerProfile();
        return host == null ? null : host.getId();
    }

    // 没有记下主人的机器：多人服返回 null（不动世界），单人里算房主的，单机玩家用别的模组摆的机器也要能干活。
    // 不会把房主写成记下的主人，也不把房主的名字写到记下的主人上。
    @Nullable
    public static ServerPlayer onlineOwner(MRUBlockEntity machine) {
        UUID id = machine.getOwner();
        MinecraftServer server = serverOf(machine);
        if (server == null) {
            return null;
        }
        if (id == null) {
            return singleplayerHost(server);
        }
        ServerPlayer player = onlinePlayer(server, id);
        if (player == null) {
            // 必须在下面刷新名字之前返回：房主不是记下的那个人，别把房主的名字写到旧 UUID 上
            return isSoloWorld(server) ? singleplayerHost(server) : null;
        }
        String name = player.getGameProfile().getName();
        if (!name.equals(machine.getOwnerName())) {
            machine.setOwner(id, name);
        }
        return player;
    }

    // 和 onlineOwner 同一套规则，只是不刷新名字；给恶魔记的召唤者这类按 UUID 记的用
    @Nullable
    public static ServerPlayer onlineActing(@Nullable MinecraftServer server, @Nullable UUID owner) {
        if (server == null) {
            return null;
        }
        if (owner == null) {
            return singleplayerHost(server);
        }
        ServerPlayer player = onlinePlayer(server, owner);
        if (player == null && isSoloWorld(server)) {
            return singleplayerHost(server);
        }
        return player;
    }

    public static OwnerState ownerState(MRUBlockEntity machine) {
        if (machine.getOwner() == null) {
            return onlineOwner(machine) != null ? OwnerState.ONLINE : OwnerState.NONE;
        }
        return onlineOwner(machine) != null ? OwnerState.ONLINE : OwnerState.OFFLINE;
    }

    // 主人不在线默认 UNKNOWN（停工等主人上线，别记成拒绝），服主关了 require_owner_online 时 ALLOW
    public static Verdict checkAsOwner(MRUBlockEntity machine, BlockPos pos) {
        Level level = machine.getLevel();
        if (level == null) {
            return Verdict.DENY;
        }
        ServerPlayer owner = onlineOwner(machine);
        if (owner != null) {
            return check(owner, level, pos, machine);
        }
        if (machine.getOwner() == null) {
            return Verdict.DENY;
        }
        return Config.requireOwnerOnline() ? Verdict.UNKNOWN : Verdict.ALLOW;
    }

    @Nullable
    private static ServerPlayer singleplayerHost(MRUBlockEntity machine) {
        return singleplayerHost(serverOf(machine));
    }

    @Nullable
    private static MinecraftServer serverOf(MRUBlockEntity machine) {
        Level level = machine.getLevel();
        return level == null ? null : level.getServer();
    }

    // isSingleplayer() 就是有房主档案，专用服和 GameTest 服都是 false；开了局域网的别人可能上线，照记下的主人算
    private static boolean isSoloWorld(@Nullable MinecraftServer server) {
        return server != null && server.isSingleplayer() && !server.isPublished();
    }

    @Nullable
    private static ServerPlayer singleplayerHost(@Nullable MinecraftServer server) {
        if (server == null || server.isDedicatedServer()) {
            return null;
        }
        GameProfile host = server.getSingleplayerProfile();
        return host == null ? null : onlinePlayer(server, host.getId());
    }

    @SubscribeEvent
    public static void onLogout(PlayerEvent.PlayerLoggedOutEvent event) {
        if (!event.getEntity().level().isClientSide) {
            forget(event.getEntity().getUUID());
        }
    }

    /** 单人游戏换存档时服务器 tick 从 0 重新数，旧缓存的到期时间会错，开服、关服都清一遍 */
    @SubscribeEvent
    public static void onServerStarting(ServerStartingEvent event) {
        reset();
    }

    @SubscribeEvent
    public static void onServerStopped(ServerStoppedEvent event) {
        reset();
    }

    private static void reset() {
        synchronized (LOCK) {
            CACHE.clear();
            BUDGET.clear();
            PLAYER_BUDGET.clear();
            budgetTick = Integer.MIN_VALUE;
            lastSweep = 0;
        }
        REMOTE_PROBES.clear();
        SAFE_EXPLOSIONS.clear();
        SAFE_EXPLOSION_FILTERS.clear();
        ONLINE_OVERRIDES.clear();
        Config.clearTestOverrides();
        // 正常都在 try-with-resources 里关掉了；这里只清服务端线程上万一漏掉的（开服 / 关服事件都在服务端线程上）
        openCollectors.set(Math.max(0, openCollectors.get() - COLLECTORS.get().size()));
        COLLECTORS.get().clear();
        int[] depth = DEPTH.get();
        depth[0] = 0;
        depth[1] = 0;
    }
}
