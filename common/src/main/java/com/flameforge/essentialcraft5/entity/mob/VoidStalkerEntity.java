package com.flameforge.essentialcraft5.entity.mob;

import com.flameforge.essentialcraft5.data.ECModifierIds;
import com.flameforge.essentialcraft5.entity.anim.MobAnimStates;
import com.flameforge.essentialcraft5.registry.ECNetherEndMobs;
import com.flameforge.essentialcraft5.registry.ECNetherEndMobs.Config.StalkerValues;
import net.minecraft.core.Holder;
import net.minecraft.core.BlockPos;
import net.minecraft.core.particles.ParticleOptions;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.chat.Component;
import net.minecraft.network.syncher.EntityDataAccessor;
import net.minecraft.network.syncher.EntityDataSerializers;
import net.minecraft.network.syncher.SynchedEntityData;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvent;
import net.minecraft.sounds.SoundSource;
import net.minecraft.tags.DamageTypeTags;
import net.minecraft.util.Mth;
import net.minecraft.util.RandomSource;
import net.minecraft.world.Difficulty;
import net.minecraft.world.DifficultyInstance;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.Mob;
import net.minecraft.world.entity.MobSpawnType;
import net.minecraft.world.entity.SpawnGroupData;
import net.minecraft.world.entity.ai.attributes.Attribute;
import net.minecraft.world.entity.ai.attributes.AttributeInstance;
import net.minecraft.world.entity.ai.attributes.AttributeModifier;
import net.minecraft.world.entity.ai.attributes.AttributeSupplier;
import net.minecraft.world.entity.ai.attributes.Attributes;
import net.minecraft.world.entity.ai.goal.FloatGoal;
import net.minecraft.world.entity.ai.goal.Goal;
import net.minecraft.world.entity.ai.goal.LookAtPlayerGoal;
import net.minecraft.world.entity.ai.goal.MeleeAttackGoal;
import net.minecraft.world.entity.ai.goal.RandomLookAroundGoal;
import net.minecraft.world.entity.ai.goal.WaterAvoidingRandomStrollGoal;
import net.minecraft.world.entity.ai.goal.target.HurtByTargetGoal;
import net.minecraft.world.entity.ai.goal.target.NearestAttackableTargetGoal;
import net.minecraft.world.entity.monster.Monster;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.LevelReader;
import net.minecraft.world.level.LightLayer;
import net.minecraft.world.level.ServerLevelAccessor;
import net.minecraft.world.phys.Vec3;
import org.jetbrains.annotations.Nullable;

import java.util.EnumSet;

// 相位时只认无视无敌的伤害（/kill、虚空）；相位状态是同步数据，要存盘。
// 闪人、拉人都走可取消的传送，落点要看得通、玩家有权限，一个合格的都没有就不挪，冷却照挂。
public class VoidStalkerEntity extends ECMonster {

    public static final byte SOLID = 0;
    public static final byte WARNING = 1;
    public static final byte PHASED = 2;

    public static final int ANIM_CLAW = 0;
    public static final int ANIM_RIFT_CLAW = 1;
    public static final int ANIM_PHASE = 2;
    public static final int ANIM_PULL = 3;

    public static final ResourceLocation PHASE_SPEED_ID = ECModifierIds.VOID_STALKER_PHASE_SPEED;
    public static final double PHASE_SPEED_BONUS = 0.3D;
    public static final float PHASED_ALPHA = 0.3F;
    public static final double PULL_MIN_DISTANCE = 5D;

    private static final EntityDataAccessor<Byte> DATA_PHASE = SynchedEntityData.defineId(VoidStalkerEntity.class, EntityDataSerializers.BYTE);
    private static final String TAG_PHASE = "phase";
    private static final String TAG_PHASE_TICKS = "phase_ticks";
    private static final String TAG_RIFT_COOLDOWN = "rift_claw_cooldown";
    private static final String TAG_PULL_COOLDOWN = "pull_cooldown";

    public final MobAnimStates anims = new MobAnimStates(4).channel(ANIM_CLAW, 1).channel(ANIM_RIFT_CLAW, 1).channel(ANIM_PULL, 1);

    private int phaseTimer;
    private int riftClawCooldown;
    private int pullCooldown;
    private int phaseChangedAt = -100;
    private byte previousPhase = SOLID;
    private byte lastSeenPhase = SOLID;

    public VoidStalkerEntity(EntityType<? extends VoidStalkerEntity> type, Level level) {
        super(type, level);
        this.xpReward = 10;
        // 一出生先实体化一会儿，几只同时刷出来时也不一起闪
        this.phaseTimer = 30 + level.random.nextInt(40);
    }

    public static AttributeSupplier.Builder createAttributes() {
        StalkerValues defaults = ECNetherEndMobs.Config.STALKER_DEFAULTS;
        return Monster.createMonsterAttributes()
                .add(Attributes.MAX_HEALTH, defaults.maxHealth())
                .add(Attributes.ARMOR, defaults.armor())
                .add(Attributes.ATTACK_DAMAGE, defaults.attackDamage())
                .add(Attributes.MOVEMENT_SPEED, 0.3D)
                .add(Attributes.FOLLOW_RANGE, 32D)
                .add(Attributes.KNOCKBACK_RESISTANCE, 0.2D);
    }

    public static boolean checkStalkerSpawnRules(EntityType<VoidStalkerEntity> type, ServerLevelAccessor level, MobSpawnType reason, BlockPos pos,
                                                 RandomSource random) {
        return level.getDifficulty() != Difficulty.PEACEFUL
                && level.getBrightness(LightLayer.BLOCK, pos) <= level.dimensionType().monsterSpawnBlockLightLimit()
                && Mob.checkMobSpawnRules(type, level, reason, pos, random);
    }

    @Override
    protected void defineSynchedData(SynchedEntityData.Builder builder) {
        super.defineSynchedData(builder);
        builder.define(DATA_PHASE, SOLID);
    }

    public void applyConfiguredAttributes() {
        StalkerValues cfg = ECNetherEndMobs.Config.stalker();
        setBase(Attributes.MAX_HEALTH, cfg.maxHealth());
        setBase(Attributes.ARMOR, cfg.armor());
        setBase(Attributes.ATTACK_DAMAGE, cfg.attackDamage());
        setHealth(getMaxHealth());
    }

    private void setBase(Holder<Attribute> attribute, double value) {
        AttributeInstance instance = getAttribute(attribute);
        if (instance != null) {
            instance.setBaseValue(value);
        }
    }

    @Nullable
    @Override
    public SpawnGroupData finalizeSpawn(ServerLevelAccessor level, DifficultyInstance difficulty, MobSpawnType reason,
                                        @Nullable SpawnGroupData spawnData) {
        applyConfiguredAttributes();
        return super.finalizeSpawn(level, difficulty, reason, spawnData);
    }

    @Override
    public float getWalkTargetValue(BlockPos pos, LevelReader level) {
        return 0F;
    }

    public byte phase() {
        return entityData.get(DATA_PHASE);
    }

    public boolean isPhased() {
        return phase() == PHASED;
    }

    public int phaseTimer() {
        return phaseTimer;
    }

    public void setPhase(byte phase, int ticks) {
        byte old = phase();
        entityData.set(DATA_PHASE, phase);
        phaseTimer = Math.max(0, ticks);
        if (old != phase && !level().isClientSide) {
            onPhaseChanged(old, phase);
        }
    }

    private void onPhaseChanged(byte from, byte to) {
        applyPhaseSpeed(to == PHASED);
        if (to == WARNING) {
            playSound(ECNetherEndMobs.SOUND_STALKER_PHASE_WARN.get(), 0.8F, 1F);
            anims.play(this, ANIM_PHASE);
        } else if (to == PHASED) {
            playSound(ECNetherEndMobs.SOUND_STALKER_PHASE_OUT.get(), 0.8F, 1F);
            burst(ParticleTypes.REVERSE_PORTAL, position(), 20);
        } else if (from == PHASED) {
            playSound(ECNetherEndMobs.SOUND_STALKER_PHASE_IN.get(), 0.8F, 1F);
            burst(ParticleTypes.PORTAL, position(), 20);
        }
    }

    private void applyPhaseSpeed(boolean phased) {
        AttributeInstance speed = getAttribute(Attributes.MOVEMENT_SPEED);
        if (speed == null) {
            return;
        }
        speed.removeModifier(PHASE_SPEED_ID);
        if (phased) {
            speed.addTransientModifier(new AttributeModifier(PHASE_SPEED_ID, PHASE_SPEED_BONUS,
                    AttributeModifier.Operation.ADD_MULTIPLIED_BASE));
        }
    }

    public void tickPhase() {
        StalkerValues cfg = ECNetherEndMobs.Config.stalker();
        if (cfg.phaseTicks() <= 0) {
            if (phase() != SOLID) {
                setPhase(SOLID, 0);
            }
            return;
        }
        if (phaseTimer > 0 && --phaseTimer > 0) {
            return;
        }
        int warning = Math.max(0, Math.min(cfg.warningTicks(), cfg.solidTicks() - 1));
        byte now = phase();
        if (now == SOLID) {
            if (warning > 0) {
                setPhase(WARNING, warning);
            } else {
                setPhase(PHASED, cfg.phaseTicks());
            }
        } else if (now == WARNING) {
            setPhase(PHASED, cfg.phaseTicks());
        } else {
            setPhase(SOLID, cfg.solidTicks() - warning);
        }
    }

    @Override
    public boolean isInvulnerableTo(DamageSource source) {
        return (isPhased() && !source.is(DamageTypeTags.BYPASSES_INVULNERABILITY)) || super.isInvulnerableTo(source);
    }

    @Override
    public boolean isPickable() {
        return !isPhased() && super.isPickable();
    }

    @Override
    public boolean isPushable() {
        return !isPhased() && super.isPushable();
    }

    public float phaseAlpha(float partialTick) {
        float age = tickCount + partialTick - phaseChangedAt;
        byte now = phase();
        if (now == WARNING) {
            return 0.65F + 0.35F * Mth.abs(Mth.cos(age * 0.9F));
        }
        if (now == PHASED) {
            return Math.max(PHASED_ALPHA, 1F - age / 4F * (1F - PHASED_ALPHA));
        }
        if (previousPhase == PHASED) {
            return Math.min(1F, PHASED_ALPHA + age / 4F * (1F - PHASED_ALPHA));
        }
        return 1F;
    }

    @Override
    public void onSyncedDataUpdated(EntityDataAccessor<?> key) {
        super.onSyncedDataUpdated(key);
        if (DATA_PHASE.equals(key) && level().isClientSide) {
            byte now = phase();
            if (now != lastSeenPhase) {
                previousPhase = lastSeenPhase;
                lastSeenPhase = now;
                phaseChangedAt = tickCount;
            }
        }
    }

    @Override
    protected void registerGoals() {
        goalSelector.addGoal(0, new FloatGoal(this));
        goalSelector.addGoal(2, new PullGoal());
        goalSelector.addGoal(3, new StalkerMeleeGoal());
        goalSelector.addGoal(7, new WaterAvoidingRandomStrollGoal(this, 0.8D));
        goalSelector.addGoal(8, new LookAtPlayerGoal(this, Player.class, 8F));
        goalSelector.addGoal(8, new RandomLookAroundGoal(this));
        targetSelector.addGoal(1, new HurtByTargetGoal(this));
        targetSelector.addGoal(2, new NearestAttackableTargetGoal<>(this, Player.class, true));
    }

    @Override
    protected void customServerAiStep() {
        super.customServerAiStep();
        tickPhase();
        if (riftClawCooldown > 0) {
            riftClawCooldown--;
        }
        if (pullCooldown > 0) {
            pullCooldown--;
        }
    }

    @Override
    public boolean doHurtTarget(Entity target) {
        if (isPhased()) {
            return false;
        }
        StalkerValues cfg = ECNetherEndMobs.Config.stalker();
        LivingEntity living = target instanceof LivingEntity l ? l : null;
        boolean rift = living != null && cfg.riftClawCooldown() > 0 && riftClawCooldown <= 0 && isSkillTarget(living);
        anims.play(this, rift ? ANIM_RIFT_CLAW : ANIM_CLAW);
        float before = living == null ? 0F : living.getHealth() + living.getAbsorptionAmount();
        boolean hit = super.doHurtTarget(target);
        if (rift && hit && living.isAlive() && living.getHealth() + living.getAbsorptionAmount() < before) {
            riftClawCooldown = cfg.riftClawCooldown();
            riftClaw(living);
        }
        return hit;
    }

    public boolean riftClaw(LivingEntity target) {
        if (!(level() instanceof ServerLevel server) || !isSkillTarget(target)) {
            return false;
        }
        StalkerValues cfg = ECNetherEndMobs.Config.stalker();
        Vec3 spot = VoidStalkerRift.blinkSpot(server, target, random, cfg.blinkMin(), cfg.blinkMax(), this);
        if (spot == null) {
            return false;
        }
        Vec3 from = target.position();
        if (!VoidStalkerRift.displace(target, spot)) {
            return false;
        }
        burst(ParticleTypes.PORTAL, from, 24);
        burst(ParticleTypes.REVERSE_PORTAL, spot, 24);
        server.playSound(null, spot.x, spot.y, spot.z, ECNetherEndMobs.SOUND_STALKER_RIFT_CLAW.get(), SoundSource.HOSTILE, 1F, 1F);
        return true;
    }

    public boolean canStartPull(@Nullable LivingEntity target) {
        StalkerValues cfg = ECNetherEndMobs.Config.stalker();
        if (!isElite() || target == null || cfg.pullCooldown() <= 0 || pullCooldown > 0 || phase() != SOLID
                || phaseTimer <= cfg.pullWarning() + 2 || !isSkillTarget(target)) {
            return false;
        }
        double dist = distanceToSqr(target);
        double range = cfg.pullRange();
        return dist >= PULL_MIN_DISTANCE * PULL_MIN_DISTANCE && dist <= range * range && hasLineOfSight(target);
    }

    public boolean pull(LivingEntity target) {
        if (!(level() instanceof ServerLevel server) || isPhased() || !target.isAlive() || !isSkillTarget(target) || !hasLineOfSight(target)) {
            return false;
        }
        double range = ECNetherEndMobs.Config.stalker().pullRange() + 4D;
        if (distanceToSqr(target) > range * range) {
            return false;
        }
        Vec3 spot = VoidStalkerRift.pullSpot(server, this, target);
        if (spot == null) {
            return false;
        }
        Vec3 from = target.position();
        if (!VoidStalkerRift.displace(target, spot)) {
            return false;
        }
        burst(ParticleTypes.REVERSE_PORTAL, from, 24);
        burst(ParticleTypes.PORTAL, spot, 24);
        server.playSound(null, spot.x, spot.y, spot.z, ECNetherEndMobs.SOUND_STALKER_RIFT_PULL.get(), SoundSource.HOSTILE, 1F, 1F);
        return true;
    }

    private void burst(ParticleOptions particle, Vec3 at, int count) {
        if (level() instanceof ServerLevel server) {
            server.sendParticles(particle, at.x, at.y + 1D, at.z, count, 0.3D, 0.6D, 0.3D, 0.2D);
        }
    }

    @Override
    public void aiStep() {
        super.aiStep();
        if (level().isClientSide) {
            byte now = phase();
            if (now == PHASED) {
                for (int i = 0; i < 2; i++) {
                    level().addParticle(ParticleTypes.REVERSE_PORTAL, getRandomX(0.5D), getRandomY(), getRandomZ(0.5D), 0D, 0.02D, 0D);
                }
            } else if (now == WARNING || (isElite() && random.nextInt(3) == 0)) {
                level().addParticle(ParticleTypes.PORTAL, getRandomX(0.5D), getRandomY() - 0.25D, getRandomZ(0.5D),
                        (random.nextDouble() - 0.5D) * 2D, -random.nextDouble(), (random.nextDouble() - 0.5D) * 2D);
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
        return ECNetherEndMobs.SOUND_STALKER_AMBIENT.get();
    }

    @Override
    protected SoundEvent getHurtSound(DamageSource source) {
        return ECNetherEndMobs.SOUND_STALKER_HURT.get();
    }

    @Override
    protected SoundEvent getDeathSound() {
        return ECNetherEndMobs.SOUND_STALKER_DEATH.get();
    }

    @Override
    public void addAdditionalSaveData(CompoundTag tag) {
        super.addAdditionalSaveData(tag);
        tag.putByte(TAG_PHASE, phase());
        tag.putInt(TAG_PHASE_TICKS, phaseTimer);
        tag.putInt(TAG_RIFT_COOLDOWN, riftClawCooldown);
        tag.putInt(TAG_PULL_COOLDOWN, pullCooldown);
    }

    // 相位时的加速是临时修饰符，没存盘，读档要补挂
    @Override
    public void readAdditionalSaveData(CompoundTag tag) {
        super.readAdditionalSaveData(tag);
        byte phase = tag.getByte(TAG_PHASE);
        if (phase < SOLID || phase > PHASED) {
            phase = SOLID;
        }
        entityData.set(DATA_PHASE, phase);
        applyPhaseSpeed(phase == PHASED);
        if (tag.contains(TAG_PHASE_TICKS)) {
            phaseTimer = Math.max(0, tag.getInt(TAG_PHASE_TICKS));
        }
        riftClawCooldown = Math.max(0, tag.getInt(TAG_RIFT_COOLDOWN));
        pullCooldown = Math.max(0, tag.getInt(TAG_PULL_COOLDOWN));
    }

    public void setCooldowns(int riftClaw, int pull) {
        this.riftClawCooldown = Math.max(0, riftClaw);
        this.pullCooldown = Math.max(0, pull);
    }

    public int riftClawCooldown() {
        return riftClawCooldown;
    }

    public int pullCooldown() {
        return pullCooldown;
    }

    private final class StalkerMeleeGoal extends MeleeAttackGoal {
        StalkerMeleeGoal() {
            super(VoidStalkerEntity.this, 1D, true);
        }

        @Override
        protected void checkAndPerformAttack(LivingEntity target) {
            if (!isPhased()) {
                super.checkAndPerformAttack(target);
            }
        }
    }

    private final class PullGoal extends Goal {
        private int warning;
        @Nullable
        private LivingEntity target;

        PullGoal() {
            setFlags(EnumSet.of(Flag.MOVE, Flag.LOOK));
        }

        @Override
        public boolean canUse() {
            return canStartPull(getTarget());
        }

        @Override
        public boolean canContinueToUse() {
            return warning > 0 && target != null && target.isAlive() && !isPhased();
        }

        @Override
        public boolean requiresUpdateEveryTick() {
            return true;
        }

        @Override
        public void start() {
            StalkerValues cfg = ECNetherEndMobs.Config.stalker();
            target = getTarget();
            warning = cfg.pullWarning();
            pullCooldown = cfg.pullCooldown();
            getNavigation().stop();
            anims.play(VoidStalkerEntity.this, ANIM_PULL);
            if (target != null) {
                level().playSound(null, target.getX(), target.getY(), target.getZ(), ECNetherEndMobs.SOUND_STALKER_RIFT_OPEN.get(),
                        SoundSource.HOSTILE, 1F, 1F);
                if (target instanceof ServerPlayer player) {
                    player.displayClientMessage(Component.translatable("message.essentialcraft5.void_stalker.rift_open"), true);
                }
            }
        }

        @Override
        public void tick() {
            if (target == null) {
                return;
            }
            getLookControl().setLookAt(target, 30F, 30F);
            if (warning % 3 == 0 && level() instanceof ServerLevel server) {
                server.sendParticles(ParticleTypes.REVERSE_PORTAL, target.getX(), target.getY() + 0.1D, target.getZ(), 6, 0.4D, 0.05D, 0.4D, 0.02D);
            }
            if (--warning == 0) {
                pull(target);
            }
        }

        @Override
        public void stop() {
            warning = 0;
            target = null;
        }
    }
}
