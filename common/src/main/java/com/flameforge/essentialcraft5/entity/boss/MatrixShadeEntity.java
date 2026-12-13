package com.flameforge.essentialcraft5.entity.boss;

import com.flameforge.essentialcraft5.entity.anim.MobAnimStates;
import com.flameforge.essentialcraft5.network.S2CBossFxPacket;
import com.flameforge.essentialcraft5.registry.ECMatrixShade;
import com.flameforge.essentialcraft5.registry.ECMobDrops;
import com.flameforge.essentialcraft5.util.ECItemEntities;
import net.minecraft.core.BlockPos;
import net.minecraft.core.particles.DustParticleOptions;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.NbtUtils;
import net.minecraft.nbt.Tag;
import net.minecraft.network.chat.Component;
import net.minecraft.network.syncher.EntityDataAccessor;
import net.minecraft.network.syncher.EntityDataSerializers;
import net.minecraft.network.syncher.SynchedEntityData;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvent;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.BossEvent;
import net.minecraft.world.DifficultyInstance;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.MobSpawnType;
import net.minecraft.world.entity.SpawnGroupData;
import net.minecraft.world.entity.ai.attributes.AttributeInstance;
import net.minecraft.world.entity.ai.attributes.AttributeSupplier;
import net.minecraft.world.entity.ai.attributes.Attributes;
import net.minecraft.world.entity.ai.goal.FloatGoal;
import net.minecraft.world.entity.ai.goal.LookAtPlayerGoal;
import net.minecraft.world.entity.ai.goal.MeleeAttackGoal;
import net.minecraft.world.entity.ai.goal.MoveTowardsRestrictionGoal;
import net.minecraft.world.entity.ai.goal.RandomLookAroundGoal;
import net.minecraft.world.entity.ai.goal.target.HurtByTargetGoal;
import net.minecraft.world.entity.ai.goal.target.NearestAttackableTargetGoal;
import net.minecraft.world.entity.monster.Monster;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.GameRules;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.ServerLevelAccessor;
import net.minecraft.world.phys.Vec3;
import org.jetbrains.annotations.Nullable;
import org.joml.Vector3f;

import java.util.ArrayList;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Set;
import java.util.UUID;

// 刷怪蛋、指令放出来的没有召唤者，照样打，但打倒了什么都不给（掉落表每个池都要 fair_kill，经验、首杀也不给），也不退还
// 三相只往前换不往回换；读档后契约不在了说明卸载期间已经按失败退过，直接散去，不会再退一次
public class MatrixShadeEntity extends ECBossMonster {

    public static final float WIDTH = 0.98F;
    public static final float HEIGHT = 3.0F;

    // 发给客户端的事件号是 100 + 段
    public static final int ANIM_FIST_LEFT = 0;
    public static final int ANIM_FIST_RIGHT = 1;
    public static final int ANIM_GRIP = 2;
    public static final int ANIM_SLAM = 3;
    public static final int ANIM_CAST = 4;
    public static final int ANIM_WHISPER = 5;
    public static final int ANIM_ARC = 6;
    public static final int ANIM_CONVERGE = 7;
    public static final int ANIM_PHASE = 8;
    public static final int ANIM_FADE = 9;
    public static final int ANIM_SLOTS = 10;

    private static final EntityDataAccessor<Byte> DATA_PHASE = SynchedEntityData.defineId(MatrixShadeEntity.class, EntityDataSerializers.BYTE);
    private static final EntityDataAccessor<Byte> DATA_FLAGS = SynchedEntityData.defineId(MatrixShadeEntity.class, EntityDataSerializers.BYTE);
    private static final byte FLAG_SHIFTING = 1;
    private static final byte FLAG_DISSIPATING = 2;
    private static final byte FLAG_ENRAGED = 4;

    private static final String TAG_ABSORBED = "absorbed";
    private static final String TAG_SUMMONER = "summoner";
    private static final String TAG_PENTACLE = "pentacle";
    private static final String TAG_HOME = "home";
    private static final String TAG_BOUND = "bound";
    private static final String TAG_FIGHT = "fight_ticks";
    private static final String TAG_PHASE = "phase";
    private static final String TAG_SHIFT = "phase_shift";
    private static final String TAG_DISSIPATE = "dissipate";
    private static final double LEASH_SLACK = 12D;
    private static final int FX_CHECK_INTERVAL = 10;

    public enum Phase {
        BODY(0x8A1C2C, 0.35F),
        MIND(0x6A2C9A, 0.6F),
        MATRIX(0xC0209A, 0.8F);

        private final int color;
        private final float strength;

        Phase(int color, float strength) {
            this.color = color;
            this.strength = strength;
        }

        public int color() {
            return color;
        }

        public float strength() {
            return strength;
        }

        public String key() {
            return name().toLowerCase(java.util.Locale.ROOT);
        }

        public static Phase byId(int id) {
            Phase[] values = values();
            return values[Math.max(0, Math.min(values.length - 1, id))];
        }

        public static Phase forHealth(float health, float max) {
            float ratio = max > 0F ? health / max : 0F;
            if (ratio > 2F / 3F) {
                return BODY;
            }
            return ratio > 1F / 3F ? MIND : MATRIX;
        }
    }

    public final MobAnimStates anims = new MobAnimStates(ANIM_SLOTS)
            .channel(ANIM_FIST_LEFT, 1).channel(ANIM_FIST_RIGHT, 1).channel(ANIM_GRIP, 1).channel(ANIM_SLAM, 1).channel(ANIM_CAST, 1)
            .channel(ANIM_WHISPER, 1).channel(ANIM_ARC, 1).channel(ANIM_CONVERGE, 1).channel(ANIM_PHASE, 1).channel(ANIM_FADE, 1);

    private final MatrixShadeSkills shadeSkills = new MatrixShadeSkills(this);
    private int absorbed;
    @Nullable
    private UUID summoner;
    @Nullable
    private BlockPos pentacle;
    @Nullable
    private BlockPos home;
    private boolean bound;
    private int fightTicks;
    private int phaseShift;
    private int dissipate = -1;
    private final Set<UUID> fxSeen = new java.util.HashSet<>();
    private boolean leftFist;
    private int dissipateSeen = -1;

    public MatrixShadeEntity(EntityType<? extends MatrixShadeEntity> type, Level level) {
        super(type, level, BossTier.BOSS, BossEvent.BossBarColor.PURPLE);
        xpReward = ECMatrixShade.Config.values().fight().experience();
    }

    public static AttributeSupplier.Builder createAttributes() {
        ECMatrixShade.Config.Fight f = ECMatrixShade.Config.DEFAULTS.fight();
        return Monster.createMonsterAttributes()
                .add(Attributes.MAX_HEALTH, f.baseHealth())
                .add(Attributes.ARMOR, f.armor())
                .add(Attributes.ARMOR_TOUGHNESS, f.toughness())
                .add(Attributes.ATTACK_DAMAGE, f.attackDamage())
                .add(Attributes.MOVEMENT_SPEED, 0.28D)
                .add(Attributes.FOLLOW_RANGE, 40D)
                .add(Attributes.KNOCKBACK_RESISTANCE, 1D);
    }

    @Override
    protected void defineSynchedData() {
        super.defineSynchedData();
        entityData.define(DATA_PHASE, (byte) 0);
        entityData.define(DATA_FLAGS, (byte) 0);
    }

    @Override
    protected void registerGoals() {
        goalSelector.addGoal(0, new FloatGoal(this));
        goalSelector.addGoal(2, new ShadeMeleeGoal(this));
        goalSelector.addGoal(4, new MoveTowardsRestrictionGoal(this, 1D));
        goalSelector.addGoal(6, new LookAtPlayerGoal(this, Player.class, 16F));
        goalSelector.addGoal(7, new RandomLookAroundGoal(this));
        targetSelector.addGoal(1, new HurtByTargetGoal(this) {
            @Override
            public boolean canUse() {
                return !dissipating() && super.canUse();
            }
        });
        targetSelector.addGoal(2, new NearestAttackableTargetGoal<>(this, Player.class, 10, true, false,
                target -> !dissipating() && isSkillTarget(target)));
    }

    public void prepareSummon(ServerPlayer player, BlockPos pentaclePos, int absorbedDamage) {
        absorbed = Math.max(0, absorbedDamage);
        summoner = player.getUUID();
        pentacle = pentaclePos.immutable();
        home = pentacle;
        bound = true;
        applyStats();
    }

    public void applyStats() {
        ECMatrixShade.Config.Fight f = ECMatrixShade.Config.values().fight();
        double health = f.baseHealth() + (f.absorbedPerHealth() > 0 ? absorbed / (double) f.absorbedPerHealth() : 0D);
        setBase(Attributes.MAX_HEALTH, health);
        setBase(Attributes.ARMOR, f.armor());
        setBase(Attributes.ARMOR_TOUGHNESS, f.toughness());
        setBase(Attributes.ATTACK_DAMAGE, f.attackDamage());
        setHealth(getMaxHealth());
        xpReward = f.experience();
    }

    private void setBase(net.minecraft.world.entity.ai.attributes.Attribute attribute, double value) {
        AttributeInstance instance = getAttribute(attribute);
        if (instance != null) {
            instance.setBaseValue(value);
        }
    }

    @Nullable
    @Override
    public SpawnGroupData finalizeSpawn(ServerLevelAccessor level, DifficultyInstance difficulty, MobSpawnType reason,
                                        @Nullable SpawnGroupData spawnData, @Nullable CompoundTag dataTag) {
        SpawnGroupData data = super.finalizeSpawn(level, difficulty, reason, spawnData, dataTag);
        if (!bound) {
            applyStats();
            home = blockPosition();
        }
        return data;
    }

    public int absorbed() {
        return absorbed;
    }

    @Nullable
    public UUID summoner() {
        return summoner;
    }

    @Nullable
    public BlockPos pentacle() {
        return pentacle;
    }

    public boolean bound() {
        return bound;
    }

    public Phase phase() {
        return Phase.byId(entityData.get(DATA_PHASE));
    }

    public boolean phaseShifting() {
        return (entityData.get(DATA_FLAGS) & FLAG_SHIFTING) != 0;
    }

    public boolean dissipating() {
        return (entityData.get(DATA_FLAGS) & FLAG_DISSIPATING) != 0;
    }

    public boolean enraged() {
        return (entityData.get(DATA_FLAGS) & FLAG_ENRAGED) != 0;
    }

    public int fightTicks() {
        return fightTicks;
    }

    public int phaseShiftTicks() {
        return phaseShift;
    }

    public int dissipateTicks() {
        return dissipate;
    }

    public MatrixShadeSkills shadeSkills() {
        return shadeSkills;
    }

    public int dissipateStartTick() {
        return dissipateSeen >= 0 ? dissipateSeen : tickCount;
    }

    @Override
    public void onSyncedDataUpdated(EntityDataAccessor<?> key) {
        super.onSyncedDataUpdated(key);
        if (DATA_FLAGS.equals(key)) {
            if (dissipating()) {
                if (dissipateSeen < 0) {
                    dissipateSeen = tickCount;
                }
            } else {
                dissipateSeen = -1;
            }
        }
    }

    public double cooldownMultiplier() {
        ECMatrixShade.Config.Fight f = ECMatrixShade.Config.values().fight();
        return fightTicks >= f.enrageTicks() ? f.enrageCooldown() : 1D;
    }

    public Vec3 arenaCenter() {
        BlockPos center = home != null ? home : pentacle;
        return center != null ? Vec3.atBottomCenterOf(center.above()) : position();
    }

    private void setFlag(byte flag, boolean on) {
        byte flags = entityData.get(DATA_FLAGS);
        byte next = (byte) (on ? flags | flag : flags & ~flag);
        if (next != flags) {
            entityData.set(DATA_FLAGS, next);
        }
    }

    @Override
    public BossDamageBudget.Limits bossLimits() {
        ECMatrixShade.Config.Fight f = ECMatrixShade.Config.values().fight();
        return BossDamageBudget.Limits.of(f.perHit(), f.perSecond());
    }

    @Override
    public BossRoster.Settings rosterSettings() {
        ECMatrixShade.Config.Fight f = ECMatrixShade.Config.values().fight();
        BossRoster.Settings arena = BossRoster.Settings.arena(f.pullRange(), f.escapeRange());
        if (dissipating()) {
            return new BossRoster.Settings(arena.engageRange(), 0D, arena.escapeRange(), false, false);
        }
        return arena;
    }

    @Override
    public @Nullable BlockPos arenaFloor() {
        return pentacle;
    }

    @Override
    public void endBoss(BossEnd reason) {
        if (level() instanceof ServerLevel server) {
            MatrixShadeContracts.fail(server, getUUID(), reason == BossEnd.PEACEFUL
                    ? MatrixShadeContracts.Failure.PEACEFUL : MatrixShadeContracts.Failure.ABANDONED);
        }
        beginDissipate();
    }

    // 异兽录只由 BossLoot.recordVictory 发给分得到掉落的人，和别的首领同一条规则
    @Override
    public void onBossDefeated(List<ServerPlayer> winners) {
        if (!(level() instanceof ServerLevel server)) {
            return;
        }
        // 多给的结晶只在这一次真把契约结掉时给（已经按失败退过的不给），也照 doMobLoot 规则
        boolean settled = MatrixShadeContracts.defeated(server, getUUID());
        int bonus = settled && server.getGameRules().getBoolean(GameRules.RULE_DOMOBLOOT) ? bonusCrystals(absorbed) : 0;
        for (ServerPlayer player : winners) {
            if (bonus > 0 && player.getUUID().equals(summoner)) {
                BossHandOver.run(server, player, () -> ECItemEntities.giveOrDrop(player, new ItemStack(ECMobDrops.MATRIX_CRYSTAL.get(), bonus)));
            }
        }
        Set<ServerPlayer> told = new LinkedHashSet<>(winners);
        told.addAll(bossRoster().online());
        for (ServerPlayer player : told) {
            player.displayClientMessage(Component.translatable("message.essentialcraft5.matrix_shade.defeated"), false);
        }
    }

    public static int bonusCrystals(int absorbed) {
        int step = ECMatrixShade.Config.values().summon().crystalStep();
        return step > 0 ? Math.max(0, absorbed) / step : 0;
    }

    @Override
    public void serverBossStep() {
        super.serverBossStep();
        if (!(level() instanceof ServerLevel server) || isRemoved() || isDeadOrDying()) {
            return;
        }
        if (dissipate >= 0) {
            tickDissipate(server);
            return;
        }
        if (bound && !MatrixShadeContracts.isOpen(server, getUUID())) {
            // 卸载期间已经按失败退过了（召唤者下线、换维度……）：只散去，不再退
            beginDissipate();
            return;
        }
        if (home == null) {
            home = blockPosition();
        }
        fightTicks++;
        if (tickCount % FX_CHECK_INTERVAL == 0) {
            sendParadoxToNewcomers();
        }
        if (phaseShift > 0 && --phaseShift == 0) {
            setFlag(FLAG_SHIFTING, false);
        }
        if (!enraged() && fightTicks >= ECMatrixShade.Config.values().fight().enrageTicks()) {
            setFlag(FLAG_ENRAGED, true);
        }
        checkPhase();
        keepToArena(server);
        shadeSkills.tick(server);
        if (tickCount % 4 == 0) {
            float[] rgb = rgb(phase().color());
            server.sendParticles(new DustParticleOptions(new Vector3f(rgb[0], rgb[1], rgb[2]), 1.2F),
                    getX(), getY() + getBbHeight() * 0.55D, getZ(), 2, 0.4D, 0.6D, 0.4D, 0D);
        }
    }

    public void checkPhase() {
        Phase want = Phase.forHealth(getHealth(), getMaxHealth());
        if (want.ordinal() > phase().ordinal()) {
            enterPhase(want);
        }
    }

    public void enterPhase(Phase next) {
        Phase previous = phase();
        entityData.set(DATA_PHASE, (byte) next.ordinal());
        phaseShift = ECMatrixShade.Config.values().fight().phaseShiftTicks();
        setFlag(FLAG_SHIFTING, phaseShift > 0);
        shadeSkills.cancelCast();
        if (previous == Phase.MIND && next != Phase.MIND) {
            discardSkills(MatrixShadeSkills.KIND_MIRROR);
            discardSkills(MatrixShadeSkills.KIND_SPIKE);
        }
        anims.play(this, ANIM_PHASE);
        playSound(ECMatrixShade.SOUND_PHASE.get(), 2F, 1F);
        sendParadox(next.strength(), next.color());
        Component name = Component.translatable("message.essentialcraft5.matrix_shade.phase." + next.key());
        for (ServerPlayer player : bossRoster().online()) {
            player.displayClientMessage(name, true);
        }
    }

    private void discardSkills(String kind) {
        for (Entity entity : skills().alive(kind)) {
            entity.discard();
        }
    }

    private void keepToArena(ServerLevel server) {
        double radius = ECMatrixShade.Config.values().fight().arenaRadius();
        Vec3 center = arenaCenter();
        restrictTo(BlockPos.containing(center), (int) Math.ceil(radius));
        if (position().distanceTo(center) > radius + LEASH_SLACK && !shadeSkills.casting()) {
            Vec3 old = position();
            moveTo(center.x, center.y, center.z, getYRot(), getXRot());
            if (!server.noCollision(this)) {
                moveTo(old.x, old.y, old.z, getYRot(), getXRot());
            } else {
                getNavigation().stop();
            }
        }
    }

    public void beginDissipate() {
        if (dissipate >= 0 || !(level() instanceof ServerLevel)) {
            return;
        }
        dissipate = Math.max(1, ECMatrixShade.Config.values().summon().dissipateTicks());
        setFlag(FLAG_DISSIPATING, true);
        shadeSkills.cancelAll();
        skills().discardAll();
        setTarget(null);
        getNavigation().stop();
        anims.play(this, ANIM_FADE);
        sendParadox(0F, phase().color());
        for (ServerPlayer player : bossRoster().online()) {
            player.displayClientMessage(Component.translatable("message.essentialcraft5.matrix_shade.fading"), true);
        }
    }

    private void tickDissipate(ServerLevel server) {
        setTarget(null);
        if (tickCount % 3 == 0) {
            server.sendParticles(ParticleTypes.REVERSE_PORTAL, getX(), getY() + getBbHeight() * 0.5D, getZ(), 6,
                    0.5D, 1D, 0.5D, 0.02D);
        }
        if (--dissipate <= 0) {
            dissipate();
        }
    }

    private void sendParadox(float strength, int color) {
        List<ServerPlayer> online = bossRoster().online();
        fxSeen.clear();
        for (ServerPlayer player : online) {
            fxSeen.add(player.getUUID());
        }
        S2CBossFxPacket.send(online, S2CBossFxPacket.of(S2CBossFxPacket.PARADOX, this, strength, (float) color));
    }

    private void sendParadoxToNewcomers() {
        List<ServerPlayer> fresh = new ArrayList<>();
        for (ServerPlayer player : bossRoster().online()) {
            if (fxSeen.add(player.getUUID())) {
                fresh.add(player);
            }
        }
        if (!fresh.isEmpty()) {
            S2CBossFxPacket.send(fresh, S2CBossFxPacket.of(S2CBossFxPacket.PARADOX, this, phase().strength(), (float) phase().color()));
        }
    }

    // 画面只罩在打它的人身上，跑出 48 格回了基地的人不该一直挂着这层颜色
    @Override
    public void onFighterLeft(UUID player, @Nullable ServerPlayer online) {
        fxSeen.remove(player);
        if (online != null && !online.hasDisconnected()) {
            S2CBossFxPacket.send(online, S2CBossFxPacket.of(S2CBossFxPacket.PARADOX, this, 0F, (float) phase().color()));
        }
    }

    public int paradoxRecipients() {
        return fxSeen.size();
    }

    private static float[] rgb(int color) {
        return new float[]{((color >> 16) & 0xFF) / 255F, ((color >> 8) & 0xFF) / 255F, (color & 0xFF) / 255F};
    }

    @Override
    public boolean isInvulnerableTo(DamageSource source) {
        if (!BossRules.unblockable(this, source) && (phaseShifting() || dissipating())) {
            return true;
        }
        return super.isInvulnerableTo(source);
    }

    @Override
    public boolean hurt(DamageSource source, float amount) {
        if (!level().isClientSide && !BossRules.unblockable(this, source) && skills().count(MatrixShadeSkills.KIND_SPIKE) > 0) {
            amount *= (float) ECMatrixShade.Config.values().skills().spikeDamageTaken();
        }
        boolean hurt = super.hurt(source, amount);
        if (hurt && !level().isClientSide && source.getEntity() instanceof ServerPlayer player) {
            shadeSkills.breakGrip(player);
        }
        return hurt;
    }

    @Override
    public boolean doHurtTarget(Entity target) {
        anims.play(this, leftFist ? ANIM_FIST_LEFT : ANIM_FIST_RIGHT);
        leftFist = !leftFist;
        return super.doHurtTarget(target);
    }

    // 契约已经按失败退过的正在散去，这时再被弄死也只是没了：退还和掉落不能两头都拿
    @Override
    protected boolean rewardsAllowed() {
        return bound && !dissipating() && level() instanceof ServerLevel server && MatrixShadeContracts.isOpen(server, getUUID());
    }

    @Override
    public void die(DamageSource source) {
        boolean wasDead = dead;
        super.die(source);
        if (wasDead || !dead || !(level() instanceof ServerLevel server)) {
            return;
        }
        shadeSkills.cancelAll();
        sendParadox(0F, phase().color());
        if (!defeatedByPlayers()) {
            // 不是参战的人打倒的（/kill、掉出世界，刚有人打过也一样）：照失败退还；契约已经结掉的什么都不做
            MatrixShadeContracts.fail(server, getUUID(), MatrixShadeContracts.Failure.NO_PLAYER_KILL);
        }
    }

    // 被别的东西直接删掉也按失败退还，卸载不算
    @Override
    public void onRemovedFromWorld() {
        super.onRemovedFromWorld();
        if (level() instanceof ServerLevel server) {
            shadeSkills.cancelAll();
            RemovalReason reason = getRemovalReason();
            if (bound && reason != null && reason.shouldDestroy()) {
                MatrixShadeContracts.fail(server, getUUID(), MatrixShadeContracts.Failure.VANISHED);
            }
        }
    }

    @Override
    public void handleEntityEvent(byte id) {
        if (!anims.handle(id, tickCount)) {
            super.handleEntityEvent(id);
        }
    }

    @Override
    protected SoundEvent getAmbientSound() {
        return ECMatrixShade.SOUND_AMBIENT.get();
    }

    @Override
    protected SoundEvent getHurtSound(DamageSource source) {
        return ECMatrixShade.SOUND_HURT.get();
    }

    @Override
    protected SoundEvent getDeathSound() {
        return ECMatrixShade.SOUND_DEATH.get();
    }

    @Override
    public SoundSource getSoundSource() {
        return SoundSource.HOSTILE;
    }

    @Override
    public void addAdditionalSaveData(CompoundTag tag) {
        super.addAdditionalSaveData(tag);
        tag.putInt(TAG_ABSORBED, absorbed);
        if (summoner != null) {
            tag.putUUID(TAG_SUMMONER, summoner);
        }
        if (pentacle != null) {
            tag.put(TAG_PENTACLE, NbtUtils.writeBlockPos(pentacle));
        }
        if (home != null) {
            tag.put(TAG_HOME, NbtUtils.writeBlockPos(home));
        }
        tag.putBoolean(TAG_BOUND, bound);
        tag.putInt(TAG_FIGHT, fightTicks);
        tag.putByte(TAG_PHASE, (byte) phase().ordinal());
        tag.putInt(TAG_SHIFT, phaseShift);
        tag.putInt(TAG_DISSIPATE, dissipate);
    }

    @Override
    public void readAdditionalSaveData(CompoundTag tag) {
        super.readAdditionalSaveData(tag);
        absorbed = Math.max(0, tag.getInt(TAG_ABSORBED));
        summoner = tag.hasUUID(TAG_SUMMONER) ? tag.getUUID(TAG_SUMMONER) : null;
        pentacle = tag.contains(TAG_PENTACLE, Tag.TAG_COMPOUND) ? NbtUtils.readBlockPos(tag.getCompound(TAG_PENTACLE)) : null;
        home = tag.contains(TAG_HOME, Tag.TAG_COMPOUND) ? NbtUtils.readBlockPos(tag.getCompound(TAG_HOME)) : pentacle;
        bound = tag.getBoolean(TAG_BOUND);
        fightTicks = Math.max(0, tag.getInt(TAG_FIGHT));
        entityData.set(DATA_PHASE, (byte) Phase.byId(tag.getByte(TAG_PHASE)).ordinal());
        phaseShift = Math.max(0, tag.getInt(TAG_SHIFT));
        dissipate = tag.contains(TAG_DISSIPATE, Tag.TAG_ANY_NUMERIC) ? Math.max(-1, tag.getInt(TAG_DISSIPATE)) : -1;
        setFlag(FLAG_SHIFTING, phaseShift > 0);
        setFlag(FLAG_DISSIPATING, dissipate >= 0);
        setFlag(FLAG_ENRAGED, fightTicks >= ECMatrixShade.Config.values().fight().enrageTicks());
        fxSeen.clear();
    }

    private static final class ShadeMeleeGoal extends MeleeAttackGoal {

        private final MatrixShadeEntity shade;

        ShadeMeleeGoal(MatrixShadeEntity shade) {
            super(shade, 1D, true);
            this.shade = shade;
        }

        private boolean free() {
            return !shade.dissipating() && !shade.phaseShifting() && !shade.shadeSkills.casting();
        }

        @Override
        public boolean canUse() {
            return free() && super.canUse();
        }

        @Override
        public boolean canContinueToUse() {
            return free() && super.canContinueToUse();
        }
    }
}
