package com.flameforge.essentialcraft5.entity;

import com.flameforge.essentialcraft5.EssentialCraft5;
import com.flameforge.essentialcraft5.api.CorruptionEffects;
import com.flameforge.essentialcraft5.api.ECCapabilities;
import com.flameforge.essentialcraft5.api.IMRUHandler;
import com.flameforge.essentialcraft5.api.MRUResistance;
import com.flameforge.essentialcraft5.mru.MRUBalance;
import com.flameforge.essentialcraft5.mru.MRUStorage;
import com.flameforge.essentialcraft5.corruption.CorruptionTicker;
import com.flameforge.essentialcraft5.corruption.PresenceClaimMemory;
import com.flameforge.essentialcraft5.entity.mob.MRUGolemGuardian;
import com.flameforge.essentialcraft5.entity.mob.MRUGolemTrigger;
import com.flameforge.essentialcraft5.registry.ECMRUCU;
import com.flameforge.essentialcraft5.util.ECProtection;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.syncher.EntityDataAccessor;
import net.minecraft.network.syncher.EntityDataSerializers;
import net.minecraft.network.syncher.SynchedEntityData;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvent;
import net.minecraft.sounds.SoundSource;
import net.minecraft.util.Mth;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.LightningBolt;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.material.PushReaction;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;
import net.minecraftforge.common.ForgeConfigSpec;
import net.minecraftforge.common.capabilities.Capability;
import net.minecraftforge.common.util.LazyOptional;
import org.jetbrains.annotations.NotNull;
import org.jetbrains.annotations.Nullable;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;

// 同格合并只在服务端每 4 刻做：原作客户端也做，会自己删实体、和服务端对不上；两个都是 0 MRU 时原作的加权平均会算出 NaN，跳过
// 存量不到 10000 时矩阵损伤恒为 0：原作公式里 MRU / 10000 是整数除法，保留
// 稳定只跳过矩阵损伤：原作稳定器靠 flag 只压这一轮的扩散和矩阵损伤，扩散不移植，合并照常；原作研究书写 95%，代码是 100%，照代码
// 没有 guardian 键的（老存档、指令、收容瓶放出来的）一律没有守护
public class MRUPresenceEntity extends Entity {

    public static final int MAX_MRU = 20000;
    private static final int CYCLE = 20;
    private static final int MERGE_INTERVAL = 4;
    private static final double PLAYER_RANGE = 12.5D;

    // 只在客户端本地播放；照样注册，/playsound 能用、不报未知音效
    public static final SoundEvent NOISE = SoundEvent.createVariableRangeEvent(EssentialCraft5.id("sound.mrucu_noise"));

    private static final EntityDataAccessor<Integer> DATA_MRU =
            SynchedEntityData.defineId(MRUPresenceEntity.class, EntityDataSerializers.INT);
    private static final EntityDataAccessor<Float> DATA_BALANCE =
            SynchedEntityData.defineId(MRUPresenceEntity.class, EntityDataSerializers.FLOAT);

    private static final String TAG_FLAG = "flag";
    private static final String TAG_STAY = "stay";
    private static final String TAG_STABILIZED_UNTIL = "stabilized_until";

    private final MRUStorage storage = new MRUStorage(MAX_MRU).onChanged(this::syncStorage);
    private final LazyOptional<IMRUHandler> mruCapability = LazyOptional.of(() -> storage);
    private boolean flag;
    // 原作 MRUEntityStorage 的默认值是 true
    private boolean alwaysStay = true;
    private int cycleTimer;
    private long stabilizedUntil;
    private MRUGolemGuardian guardian = MRUGolemGuardian.NONE;

    public float renderIndex;
    public float renderIndexO;

    public MRUPresenceEntity(EntityType<? extends MRUPresenceEntity> type, Level level) {
        super(type, level);
        this.noPhysics = true;
        // 射线比碰撞箱大得多，不能按碰撞箱做视锥剔除
        this.noCulling = true;
    }

    public static MRUPresenceEntity create(Level level, double x, double y, double z, int mru, float balance,
                                           boolean flag, boolean alwaysStay) {
        MRUPresenceEntity presence = new MRUPresenceEntity(ECMRUCU.MRU_PRESENCE.get(), level);
        presence.moveTo(x, y, z, 0F, 0F);
        presence.storage.setMRU(mru);
        presence.storage.setBalance(balance);
        presence.flag = flag;
        presence.alwaysStay = alwaysStay;
        return presence;
    }

    @Nullable
    public static MRUPresenceEntity findClosest(Level level, BlockPos pos, int radius) {
        Vec3 center = Vec3.atCenterOf(pos);
        AABB box = new AABB(pos).inflate(radius, radius / 2, radius);
        MRUPresenceEntity closest = null;
        double best = Double.MAX_VALUE;
        for (MRUPresenceEntity presence : level.getEntitiesOfClass(MRUPresenceEntity.class, box, Entity::isAlive)) {
            double distance = presence.distanceToSqr(center);
            if (distance < best) {
                best = distance;
                closest = presence;
            }
        }
        return closest;
    }

    public static List<MRUPresenceEntity> findNear(Level level, BlockPos pos, int radius) {
        Vec3 center = Vec3.atCenterOf(pos);
        AABB box = new AABB(pos).inflate(radius, radius / 2, radius);
        List<MRUPresenceEntity> found = new ArrayList<>(level.getEntitiesOfClass(MRUPresenceEntity.class, box, Entity::isAlive));
        found.sort(Comparator.comparingDouble(presence -> presence.distanceToSqr(center)));
        return found;
    }

    public IMRUHandler getStorage() {
        return storage;
    }

    public int getMRU() {
        return level().isClientSide ? entityData.get(DATA_MRU) : storage.getMRU();
    }

    public float getBalance() {
        return level().isClientSide ? entityData.get(DATA_BALANCE) : storage.getBalance();
    }

    public boolean getFlag() {
        return flag;
    }

    public void setFlag(boolean flag) {
        this.flag = flag;
    }

    public boolean isAlwaysStay() {
        return alwaysStay;
    }

    public void setAlwaysStay(boolean alwaysStay) {
        this.alwaysStay = alwaysStay;
    }

    public void stabilize(int ticks) {
        if (ticks > 0) {
            stabilizedUntil = Math.max(stabilizedUntil, level().getGameTime() + ticks);
        }
    }

    public boolean isStabilized() {
        return level().getGameTime() < stabilizedUntil;
    }

    public long getStabilizedUntil() {
        return stabilizedUntil;
    }

    public MRUGolemGuardian getGuardian() {
        return guardian;
    }

    public void setGuardian(MRUGolemGuardian guardian) {
        this.guardian = guardian == null ? MRUGolemGuardian.NONE : guardian;
    }

    private void syncStorage() {
        if (!level().isClientSide) {
            entityData.set(DATA_MRU, storage.getMRU());
            entityData.set(DATA_BALANCE, storage.getBalance());
        }
    }

    @Override
    protected void defineSynchedData() {
        entityData.define(DATA_MRU, 0);
        entityData.define(DATA_BALANCE, MRUBalance.PURE);
    }

    @Override
    protected void readAdditionalSaveData(CompoundTag tag) {
        storage.deserializeNBT(tag);
        flag = tag.getBoolean(TAG_FLAG);
        alwaysStay = !tag.contains(TAG_STAY) || tag.getBoolean(TAG_STAY);
        stabilizedUntil = Math.max(0L, tag.getLong(TAG_STABILIZED_UNTIL));
        guardian = MRUGolemGuardian.load(tag);
        syncStorage();
    }

    @Override
    protected void addAdditionalSaveData(CompoundTag tag) {
        tag.merge(storage.serializeNBT());
        tag.putBoolean(TAG_FLAG, flag);
        tag.putBoolean(TAG_STAY, alwaysStay);
        if (stabilizedUntil > 0L) {
            tag.putLong(TAG_STABILIZED_UNTIL, stabilizedUntil);
        }
        guardian.save(tag);
    }

    @Override
    public void tick() {
        // 不调 super.tick()：baseTick 管的着火、水流推动、下界传送门、疾跑粒子，聚集体都用不上
        checkBelowWorld();
        firstTick = false;
        setDeltaMovement(Vec3.ZERO);
        if (level().isClientSide) {
            clientTick();
            return;
        }
        if (tickCount % MERGE_INTERVAL == 0) {
            merge();
        }
        if (guardian.pending() && tickCount % CYCLE == 0) {
            MRUGolemTrigger.checkDrift(this);
        }
        if (--cycleTimer <= 0) {
            cycleTimer = CYCLE;
            cycle();
        }
    }

    private void clientTick() {
        renderIndexO = renderIndex;
        renderIndex += 0.001F * getBalance();
        if (renderIndex > 4F) {
            // 4 正好转一圈（×90°），两个一起减，插值不会跳
            renderIndex -= 4F;
            renderIndexO -= 4F;
        }
        // 原作客户端每刻 2.5% 概率播嗡鸣，音量 MRU/60000
        // 原作的录音来自 freesfx，不许再分发，声音定义改指原版信标的环境嗡鸣
        if (random.nextFloat() < 0.025F) {
            level().playLocalSound(getX(), getY(), getZ(), NOISE, SoundSource.BLOCKS,
                    getMRU() / 60000F, 0.1F + random.nextFloat(), false);
        }
    }

    private void merge() {
        AABB box = new AABB(getX() - 0.5D, getY() - 0.5D, getZ() - 0.5D, getX() + 0.5D, getY() + 0.5D, getZ() + 0.5D);
        int mine = storage.getMRU();
        List<MRUPresenceEntity> smaller = level().getEntitiesOfClass(MRUPresenceEntity.class, box,
                other -> other != this && other.isAlive() && other.storage.getMRU() <= mine);
        for (MRUPresenceEntity other : smaller) {
            absorb(other);
        }
    }

    public void absorb(MRUPresenceEntity other) {
        if (other == this || !other.isAlive()) {
            return;
        }
        int mine = storage.getMRU();
        int theirs = other.storage.getMRU();
        other.discard();
        if (mine + theirs > 0) {
            storage.setBalance((storage.getBalance() * mine + other.storage.getBalance() * theirs) / (mine + theirs));
        }
        storage.addMRU(theirs, true);
        alwaysStay |= other.alwaysStay;
        stabilizedUntil = Math.max(stabilizedUntil, other.stabilizedUntil);
        guardian = MRUGolemGuardian.merge(guardian, other.guardian);
    }

    private void cycle() {
        runCycle(level().players());
    }

    // GameTest 的模拟玩家不在 level.players() 里，由测试传进来
    public void runCycle(List<? extends Player> players) {
        if (flag) {
            flag = false;
            return;
        }
        // 原作这里往外放腐化方块、让腐化方块长大；腐化不扩散，不移植
        int tier = storage.getMRU() / 10000;
        if (tier > 0 && !isStabilized()) {
            damagePlayerMatrices(tier, players);
        }
        if (!alwaysStay && storage.getMRU() <= 0) {
            discard();
        }
    }

    private void damagePlayerMatrices(int tier, List<? extends Player> players) {
        AABB range = new AABB(getX() - PLAYER_RANGE, getY() - PLAYER_RANGE, getZ() - PLAYER_RANGE,
                getX() + PLAYER_RANGE, getY() + PLAYER_RANGE, getZ() + PLAYER_RANGE);
        for (Player player : players) {
            if (player.isCreative() || player.isSpectator() || !player.isAlive() || !range.intersects(player.getBoundingBox())) {
                continue;
            }
            float resistance = rayResistance(player.position());
            if (random.nextInt(Math.max(1, Mth.floor(resistance))) != 0) {
                continue;
            }
            int added = matrixDamage(tier, MRUResistance.vulnerability(player, MRUResistance.Type.MRU_CORRUPTION));
            if (added > 0 && mayAffect(player)) {
                player.getCapability(ECCapabilities.PLAYER_DATA).ifPresent(data -> {
                    CorruptionEffects.addMatrixDamage(data, added);
                    if (player instanceof ServerPlayer serverPlayer && ECProtection.isRealPlayer(serverPlayer)) {
                        CorruptionTicker.noticePresence(serverPlayer);
                    }
                });
            }
        }
    }

    // 只对这一轮真会加上损伤的人问，结论记一段时间：每问一次都是以玩家身份发一次破坏事件，混合端上插件会当成他真挖了一格
    // 不是真玩家的（GameTest 的模拟玩家）不探测，照旧受影响
    private boolean mayAffect(Player player) {
        if (!CorruptionEffects.respectClaims() || !ECProtection.isRealPlayer(player)) {
            return true;
        }
        return PresenceClaimMemory.check((ServerPlayer) player, this) == ECProtection.Verdict.ALLOW;
    }

    // 用 double 算：原作用 float，易伤 1（封顶 0.99）时每级得 39，这里得 40，手册按每级 40 写
    // 易伤一律封顶 0.99：原作只在 ≥ 1 时换，落在 (0.99, 1) 之间反而不封顶（0.999 时每级 400）
    public static int matrixDamage(int tier, float vulnerability) {
        double capped = Math.min(vulnerability, 0.99F);
        double damage = 4D * tier / (10D - 10D * capped);
        return damage >= 1D ? (int) Math.min(Integer.MAX_VALUE, Math.floor(damage)) : 0;
    }

    private float rayResistance(Vec3 target) {
        Vec3 from = position();
        Vec3 delta = target.subtract(from);
        double length = delta.length();
        float max = 1F;
        BlockPos.MutableBlockPos pos = new BlockPos.MutableBlockPos();
        for (double j = 0D; j < length; j += 0.5D) {
            double t = j / length;
            pos.set(Mth.floor(from.x + delta.x * t), Mth.floor(from.y + delta.y * t), Mth.floor(from.z + delta.z * t));
            max = Math.max(max, MRUResistances.get(level().getBlockState(pos)));
        }
        return max;
    }

    @Override
    public boolean hurt(DamageSource source, float amount) {
        return false;
    }

    @Override
    public boolean isAttackable() {
        return false;
    }

    @Override
    public boolean isPickable() {
        return false;
    }

    @Override
    public boolean isPushable() {
        return false;
    }

    @Override
    public boolean ignoreExplosion() {
        return true;
    }

    @Override
    public boolean isNoGravity() {
        return true;
    }

    @Override
    public PushReaction getPistonPushReaction() {
        return PushReaction.IGNORE;
    }

    @Override
    public boolean canChangeDimensions() {
        return false;
    }

    @Override
    public boolean displayFireAnimation() {
        return false;
    }

    @Override
    public boolean isIgnoringBlockTriggers() {
        return true;
    }

    @Override
    protected MovementEmission getMovementEmission() {
        return MovementEmission.NONE;
    }

    @Override
    public void thunderHit(ServerLevel level, LightningBolt bolt) {
    }

    // 默认按碰撞箱大小（0.3 格 → 19 格）定渲染距离；射线最长近 2 格，放到和追踪距离一样的 64 格
    @Override
    public boolean shouldRenderAtSqrDistance(double distanceSqr) {
        double range = 64D * getViewScale();
        return distanceSqr < range * range;
    }

    @Override
    public <T> LazyOptional<T> getCapability(@NotNull Capability<T> cap, @Nullable Direction side) {
        // 父类构造时字段还没初始化，要判空
        if (cap == ECCapabilities.MRU && mruCapability != null) {
            return mruCapability.cast();
        }
        return super.getCapability(cap, side);
    }

    @Override
    public void invalidateCaps() {
        super.invalidateCaps();
        if (mruCapability != null) {
            mruCapability.invalidate();
        }
    }

    public static final class Config {
        public static ForgeConfigSpec.ConfigValue<List<? extends String>> blockResistances;

        public static void define(ForgeConfigSpec.Builder builder) {
            builder.push("mru_presence");
            blockResistances = builder.comment(
                            "MRU resistance of blocks between an MRUCU and a player, as \"namespace:block=resistance\".",
                            "A player is affected with a chance of 1/floor(max resistance along the line); unlisted blocks count as 1.",
                            "Entries for blocks that do not exist (yet) are ignored.",
                            "MRU 聚集体到玩家之间方块的 MRU 抗性，格式「命名空间:方块=抗性」。",
                            "玩家受影响的概率是 1/⌊连线上的最大抗性⌋，没列出的方块算 1；不存在（还没移植）的方块会被忽略。")
                    .defineListAllowEmpty("block_resistances", MRUResistances.DEFAULTS, MRUResistances::isValidEntry);
            builder.pop();
        }
    }
}
