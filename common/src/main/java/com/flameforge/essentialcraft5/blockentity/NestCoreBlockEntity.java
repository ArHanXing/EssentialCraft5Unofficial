package com.flameforge.essentialcraft5.blockentity;

import com.flameforge.essentialcraft5.EssentialCraft5;
import com.flameforge.essentialcraft5.block.hoanna.NestCoreBlock;
import com.flameforge.essentialcraft5.entity.mob.ECMonster;
import com.flameforge.essentialcraft5.entity.mob.MobDamageShare;
import com.flameforge.essentialcraft5.hoanna.nest.HoannaNestType;
import com.flameforge.essentialcraft5.hoanna.nest.HoannaNestTypes;
import com.flameforge.essentialcraft5.hoanna.nest.HoannaNests;
import com.flameforge.essentialcraft5.registry.ECHoannaFramework;
import com.flameforge.essentialcraft5.util.SpawnOrigin;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.HolderLookup;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.ListTag;
import net.minecraft.nbt.Tag;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.tags.FluidTags;
import net.minecraft.util.RandomSource;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.Mob;
import net.minecraft.world.entity.MobSpawnType;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.level.ChunkPos;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;
import net.neoforged.neoforge.event.EventHooks;
import org.jetbrains.annotations.Nullable;

import java.util.Collections;
import java.util.Iterator;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.UUID;

// 放不出来、或者最后几只是被删掉的，都等 RETRY_TICKS 再放，免得放了删、删了放地循环刷一整波。
// 没打完就结束的（收回、被删、转和平、类型丢了），打死过一只就照清完进 DORMANT：不然打掉精英、留一只走开，回来又是一整波。
// 到期刻都按主世界的 gameTime 记：海纳尔和主世界的 gameTime 不一样，按所在世界记的话换了世界计时会乱。
// 来源先记 NEST 再走 onFinalizeSpawn，被取消的不放；持久标签记核心的世界和坐标，读档时重新拴上。
public class NestCoreBlockEntity extends BlockEntity {

    public static final int CHECK_INTERVAL = 40;
    public static final int DORMANT_CHECK_INTERVAL = 200;
    public static final int RETRY_TICKS = 1_200;
    public static final double NEARBY_ACTIVE_RADIUS = 48D;
    public static final int MAX_CREDITS = 32;
    public static final int SPOT_ATTEMPTS = 12;
    public static final int SPOT_UP = 3;
    public static final int SPOT_DOWN = 4;

    public static final ResourceLocation ADVANCEMENT = EssentialCraft5.id("guide/hoanna_explore/nest");

    private static final String TAG_TYPE = "type";
    private static final String TAG_WAVE = "wave";
    private static final String TAG_CREDIT = "credit";
    private static final String TAG_ID = "id";
    private static final String TAG_LAST = "last";
    private static final String TAG_DAMAGE = "damage";
    private static final String TAG_DORMANT_UNTIL = "dormant_until";
    private static final String TAG_RETRY_AT = "retry_at";
    private static final String TAG_ABSENT = "absent";
    private static final String TAG_KILLED = "killed";
    private static final long UNKNOWN_POS = Long.MIN_VALUE;

    public enum Outcome {
        IDLE,
        NO_TYPE,
        PEACEFUL,
        COOLDOWN,
        CAPPED,
        SPAWNED,
        SPAWN_FAILED,
        FIGHTING,
        RESET,
        VANISHED,
        RECHARGED
    }

    @Nullable
    private ResourceLocation typeId;
    private final Map<UUID, Long> wave = new LinkedHashMap<>();
    private final Map<UUID, Float> credit = new LinkedHashMap<>();
    private long dormantUntil;
    private long retryAt;
    private int absentTicks;
    private boolean killedAny;

    public NestCoreBlockEntity(BlockPos pos, BlockState state) {
        super(ECHoannaFramework.NEST_CORE_BE.get(), pos, state);
    }

    public static void serverTick(Level level, BlockPos pos, BlockState state, NestCoreBlockEntity be) {
        if (!(level instanceof ServerLevel server)) {
            return;
        }
        int interval = state.getValue(NestCoreBlock.PHASE) == NestCoreBlock.Phase.DORMANT ? DORMANT_CHECK_INTERVAL : CHECK_INTERVAL;
        if (Math.floorMod(level.getGameTime() + stagger(pos), interval) != 0) {
            return;
        }
        be.check(server);
    }

    public static int stagger(BlockPos pos) {
        long h = pos.asLong() * 0x9E3779B97F4A7C15L;
        return (int) Math.floorMod(h ^ (h >>> 31), DORMANT_CHECK_INTERVAL);
    }

    public Outcome check(ServerLevel level) {
        HoannaNestType type = HoannaNestTypes.get(typeId);
        long now = HoannaNests.now(level);
        return switch (phase()) {
            case DORMANT -> {
                if (now >= dormantUntil) {
                    setPhase(level, NestCoreBlock.Phase.ARMED);
                    yield Outcome.RECHARGED;
                }
                yield Outcome.IDLE;
            }
            case ARMED -> checkArmed(level, type, now);
            case ACTIVE -> checkActive(level, type);
        };
    }

    private Outcome checkArmed(ServerLevel level, @Nullable HoannaNestType type, long now) {
        if (type == null) {
            return Outcome.NO_TYPE;
        }
        if (HoannaNests.peaceful(level)) {
            return Outcome.PEACEFUL;
        }
        if (now < retryAt) {
            return Outcome.COOLDOWN;
        }
        List<Player> near = HoannaNests.fighters(level, Vec3.atCenterOf(worldPosition), type.activateRadius());
        if (near.isEmpty()) {
            return Outcome.IDLE;
        }
        int cap = ECHoannaFramework.Config.maxActivePerPlayer();
        for (Player player : near) {
            if (HoannaNests.activeNear(level, player.position(), NEARBY_ACTIVE_RADIUS, worldPosition) >= cap) {
                return Outcome.CAPPED;
            }
        }
        credit.clear();
        absentTicks = 0;
        int spawned = spawnWave(level, type);
        if (spawned == 0) {
            retryAt = now + RETRY_TICKS;
            setChanged();
            return Outcome.SPAWN_FAILED;
        }
        retryAt = 0L;
        setPhase(level, NestCoreBlock.Phase.ACTIVE);
        return Outcome.SPAWNED;
    }

    private Outcome checkActive(ServerLevel level, @Nullable HoannaNestType type) {
        if (type == null) {
            recall(level);
            return Outcome.NO_TYPE;
        }
        if (HoannaNests.peaceful(level)) {
            recall(level);
            return Outcome.PEACEFUL;
        }
        boolean changed = false;
        for (Iterator<Map.Entry<UUID, Long>> it = wave.entrySet().iterator(); it.hasNext(); ) {
            Map.Entry<UUID, Long> entry = it.next();
            Entity member = level.getEntity(entry.getKey());
            if (member != null) {
                if (member.isAlive()) {
                    long at = member.blockPosition().asLong();
                    if (at != entry.getValue()) {
                        entry.setValue(at);
                        changed = true;
                    }
                } else {
                    it.remove();
                    changed = true;
                }
            } else if (entry.getValue() == UNKNOWN_POS || level.areEntitiesLoaded(ChunkPos.asLong(BlockPos.of(entry.getValue())))) {
                // 它在的区块实体都加载着却找不到：被别的东西删掉了
                it.remove();
                changed = true;
            }
        }
        if (changed) {
            setChanged();
        }
        if (wave.isEmpty()) {
            // 剩下的几只不是被打死、是被删掉的：多半是清怪插件、别的模组干的。照「一只都没放出来」那样等 RETRY_TICKS 再放，
            // 免得放 → 删 → 下一次检查又放一整波地循环刷生成；打死过的照清完那样休眠
            credit.clear();
            if (restAfterKills(level, type)) {
                return Outcome.VANISHED;
            }
            retryAt = HoannaNests.now(level) + RETRY_TICKS;
            EssentialCraft5.LOGGER.debug("[海纳尔巢穴] {} 在 {} 放出的这一波还没打完就全没了（被别的东西删掉），{} 刻后再放",
                    typeId, worldPosition, RETRY_TICKS);
            setPhase(level, NestCoreBlock.Phase.ARMED);
            return Outcome.VANISHED;
        }
        if (HoannaNests.fighters(level, Vec3.atCenterOf(worldPosition), type.leashRadius()).isEmpty()) {
            absentTicks += CHECK_INTERVAL;
            setChanged();
            if (absentTicks >= type.reset(ECHoannaFramework.Config.resetTicks())) {
                recall(level);
                return Outcome.RESET;
            }
        } else if (absentTicks != 0) {
            absentTicks = 0;
            setChanged();
        }
        return Outcome.FIGHTING;
    }

    public int spawnWave(ServerLevel level, HoannaNestType type) {
        wave.clear();
        killedAny = false;
        RandomSource random = level.random;
        for (HoannaNestType.Member member : type.members()) {
            for (int i = 0; i < member.count() && wave.size() < HoannaNestType.MAX_WAVE; i++) {
                spawnOne(level, type, member, random);
            }
        }
        setChanged();
        return wave.size();
    }

    private void spawnOne(ServerLevel level, HoannaNestType type, HoannaNestType.Member member, RandomSource random) {
        Vec3 spot = findSpot(level, worldPosition, member.type(), type.spawnRadius(), random);
        if (spot == null) {
            return;
        }
        Entity created = member.type().create(level);
        if (!(created instanceof Mob mob)) {
            if (created != null) {
                EssentialCraft5.LOGGER.warn("[海纳尔巢穴] {} 里的 {} 不是生物，放不出来", type.id(), EntityType.getKey(member.type()));
            }
            return;
        }
        mob.moveTo(spot.x, spot.y, spot.z, random.nextFloat() * 360F, 0F);
        mob.setYHeadRot(mob.getYRot());
        SpawnOrigin.set(mob, SpawnOrigin.Origin.NEST);
        HoannaNests.tagMember(mob, level, worldPosition, type.leashRadius());
        EventHooks.finalizeMobSpawn(mob, level, level.getCurrentDifficultyAt(mob.blockPosition()), MobSpawnType.EVENT, null);
        if (mob.isSpawnCancelled()) {
            return;
        }
        if (mob instanceof ECMonster monster) {
            monster.setElite(member.leader());
        }
        mob.setPersistenceRequired();
        HoannaNests.leash(mob, worldPosition, type.leashRadius());
        // 先记进这一波再进世界：进世界时的加入事件会核对它在不在名单里
        wave.put(mob.getUUID(), mob.blockPosition().asLong());
        if (!level.addFreshEntity(mob)) {
            wave.remove(mob.getUUID());
        }
    }

    @Nullable
    public static Vec3 findSpot(ServerLevel level, BlockPos core, EntityType<?> type, int radius, RandomSource random) {
        for (int attempt = 0; attempt < SPOT_ATTEMPTS; attempt++) {
            int x = core.getX() + random.nextInt(radius * 2 + 1) - radius;
            int z = core.getZ() + random.nextInt(radius * 2 + 1) - radius;
            if (x == core.getX() && z == core.getZ()) {
                continue;
            }
            BlockPos column = new BlockPos(x, core.getY(), z);
            if (!level.hasChunkAt(column)) {
                continue;
            }
            for (int dy = SPOT_UP; dy >= -SPOT_DOWN; dy--) {
                BlockPos feet = column.above(dy);
                BlockPos below = feet.below();
                if (!level.getBlockState(below).isFaceSturdy(level, below, Direction.UP)) {
                    continue;
                }
                double px = x + 0.5D;
                double pz = z + 0.5D;
                AABB box = type.getDimensions().makeBoundingBox(px, feet.getY(), pz);
                if (level.getFluidState(feet).is(FluidTags.LAVA) || !level.noCollision(box)) {
                    continue;
                }
                return new Vec3(px, feet.getY(), pz);
            }
        }
        return null;
    }

    public void recall(ServerLevel level) {
        discardWave(level);
        if (!restAfterKills(level, HoannaNestTypes.get(typeId))) {
            setPhase(level, NestCoreBlock.Phase.ARMED);
        }
    }

    private void discardWave(ServerLevel level) {
        for (UUID id : wave.keySet()) {
            Entity member = level.getEntity(id);
            if (member != null) {
                member.discard();
            }
        }
        wave.clear();
        credit.clear();
        absentTicks = 0;
    }

    private boolean restAfterKills(ServerLevel level, @Nullable HoannaNestType type) {
        if (!killedAny) {
            return false;
        }
        killedAny = false;
        int recharge = type == null ? ECHoannaFramework.Config.rechargeTicks() : type.recharge(ECHoannaFramework.Config.rechargeTicks());
        dormantUntil = HoannaNests.now(level) + recharge;
        setPhase(level, NestCoreBlock.Phase.DORMANT);
        return true;
    }

    public void onMemberDied(ServerLevel level, LivingEntity member) {
        if (wave.remove(member.getUUID()) == null) {
            return;
        }
        killedAny = true;
        MobDamageShare.contributors(member).forEach(this::addCredit);
        setChanged();
        if (wave.isEmpty() && phase() == NestCoreBlock.Phase.ACTIVE) {
            settle(level, member);
        }
    }

    private void addCredit(UUID player, float damage) {
        if (!(damage > 0F) || !Float.isFinite(damage)) {
            return;
        }
        Float had = credit.get(player);
        if (had == null && credit.size() >= MAX_CREDITS) {
            return;
        }
        credit.put(player, (had == null ? 0F : had) + damage);
    }

    private void settle(ServerLevel level, LivingEntity lastKilled) {
        HoannaNestType type = HoannaNestTypes.get(typeId);
        if (type != null) {
            for (ServerPlayer player : HoannaNests.rewardees(level, Vec3.atCenterOf(worldPosition), type.activateRadius(), credit)) {
                HoannaNests.giveReward(level, type, lastKilled, player);
            }
        }
        credit.clear();
        absentTicks = 0;
        killedAny = true;
        restAfterKills(level, type);
    }

    public NestCoreBlock.Phase phase() {
        BlockState state = getBlockState();
        return state.hasProperty(NestCoreBlock.PHASE) ? state.getValue(NestCoreBlock.PHASE) : NestCoreBlock.Phase.ARMED;
    }

    private void setPhase(ServerLevel level, NestCoreBlock.Phase phase) {
        BlockState state = getBlockState();
        if (state.hasProperty(NestCoreBlock.PHASE) && state.getValue(NestCoreBlock.PHASE) != phase) {
            level.setBlock(worldPosition, state.setValue(NestCoreBlock.PHASE, phase), Block.UPDATE_CLIENTS);
        }
        HoannaNests.setActive(level, worldPosition, phase == NestCoreBlock.Phase.ACTIVE);
        setChanged();
    }

    @Nullable
    public ResourceLocation typeId() {
        return typeId;
    }

    public void setType(@Nullable ResourceLocation type) {
        this.typeId = type;
        setChanged();
    }

    public Set<UUID> waveIds() {
        return Collections.unmodifiableSet(wave.keySet());
    }

    public Map<UUID, Float> credits() {
        return Collections.unmodifiableMap(credit);
    }

    public long dormantUntil() {
        return dormantUntil;
    }

    public long retryAt() {
        return retryAt;
    }

    public int absentTicks() {
        return absentTicks;
    }

    public boolean arm(ServerLevel level) {
        if (phase() == NestCoreBlock.Phase.ACTIVE) {
            return false;
        }
        dormantUntil = 0L;
        retryAt = 0L;
        setPhase(level, NestCoreBlock.Phase.ARMED);
        return true;
    }

    public void resetAll(ServerLevel level) {
        discardWave(level);
        killedAny = false;
        dormantUntil = 0L;
        retryAt = 0L;
        setPhase(level, NestCoreBlock.Phase.ARMED);
    }

    public boolean killedAny() {
        return killedAny;
    }

    @Override
    public void onLoad() {
        super.onLoad();
        if (level instanceof ServerLevel server && phase() == NestCoreBlock.Phase.ACTIVE) {
            HoannaNests.setActive(server, worldPosition, true);
        }
    }

    @Override
    public void setRemoved() {
        super.setRemoved();
        if (level instanceof ServerLevel server) {
            HoannaNests.setActive(server, worldPosition, false);
        }
    }

    @Override
    protected void saveAdditional(CompoundTag tag, HolderLookup.Provider registries) {
        super.saveAdditional(tag, registries);
        if (typeId != null) {
            tag.putString(TAG_TYPE, typeId.toString());
        }
        if (!wave.isEmpty()) {
            ListTag list = new ListTag();
            wave.forEach((id, last) -> {
                CompoundTag entry = new CompoundTag();
                entry.putUUID(TAG_ID, id);
                entry.putLong(TAG_LAST, last);
                list.add(entry);
            });
            tag.put(TAG_WAVE, list);
        }
        if (!credit.isEmpty()) {
            ListTag list = new ListTag();
            credit.forEach((id, damage) -> {
                CompoundTag entry = new CompoundTag();
                entry.putUUID(TAG_ID, id);
                entry.putFloat(TAG_DAMAGE, damage);
                list.add(entry);
            });
            tag.put(TAG_CREDIT, list);
        }
        if (dormantUntil != 0L) {
            tag.putLong(TAG_DORMANT_UNTIL, dormantUntil);
        }
        if (retryAt != 0L) {
            tag.putLong(TAG_RETRY_AT, retryAt);
        }
        if (absentTicks != 0) {
            tag.putInt(TAG_ABSENT, absentTicks);
        }
        if (killedAny) {
            tag.putBoolean(TAG_KILLED, true);
        }
    }

    @Override
    public void loadAdditional(CompoundTag tag, HolderLookup.Provider registries) {
        super.loadAdditional(tag, registries);
        typeId = tag.contains(TAG_TYPE, Tag.TAG_STRING) ? ResourceLocation.tryParse(tag.getString(TAG_TYPE)) : null;
        wave.clear();
        ListTag waveList = tag.getList(TAG_WAVE, Tag.TAG_COMPOUND);
        for (int i = 0; i < waveList.size() && wave.size() < HoannaNestType.MAX_WAVE; i++) {
            CompoundTag entry = waveList.getCompound(i);
            if (entry.hasUUID(TAG_ID)) {
                wave.put(entry.getUUID(TAG_ID), entry.contains(TAG_LAST, Tag.TAG_LONG) ? entry.getLong(TAG_LAST) : UNKNOWN_POS);
            }
        }
        credit.clear();
        ListTag creditList = tag.getList(TAG_CREDIT, Tag.TAG_COMPOUND);
        for (int i = 0; i < creditList.size(); i++) {
            CompoundTag entry = creditList.getCompound(i);
            if (entry.hasUUID(TAG_ID)) {
                addCredit(entry.getUUID(TAG_ID), entry.getFloat(TAG_DAMAGE));
            }
        }
        dormantUntil = tag.getLong(TAG_DORMANT_UNTIL);
        retryAt = tag.getLong(TAG_RETRY_AT);
        absentTicks = Math.max(0, tag.getInt(TAG_ABSENT));
        killedAny = tag.getBoolean(TAG_KILLED);
    }
}
