package com.flameforge.essentialcraft5.entity.mob.hoanna;

import com.flameforge.essentialcraft5.entity.OrbitalStrikeEntity;
import com.flameforge.essentialcraft5.entity.mob.ECFlyingMonster;
import com.flameforge.essentialcraft5.entity.mob.MobSpawnRules;
import com.flameforge.essentialcraft5.entity.mob.MobWeakness;
import com.flameforge.essentialcraft5.hoanna.HoannaSpawnHooks;
import com.flameforge.essentialcraft5.registry.ECHoannaNativesC;
import com.flameforge.essentialcraft5.registry.ECHoannaNativesC.Config.PatrollerValues;
import net.minecraft.core.Holder;
import net.minecraft.core.BlockPos;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.syncher.EntityDataAccessor;
import net.minecraft.network.syncher.EntityDataSerializers;
import net.minecraft.network.syncher.SynchedEntityData;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.sounds.SoundEvent;
import net.minecraft.tags.TagKey;
import net.minecraft.util.RandomSource;
import net.minecraft.world.DifficultyInstance;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.MobSpawnType;
import net.minecraft.world.entity.SpawnGroupData;
import net.minecraft.world.entity.ai.attributes.Attribute;
import net.minecraft.world.entity.ai.attributes.AttributeInstance;
import net.minecraft.world.entity.ai.attributes.AttributeSupplier;
import net.minecraft.world.entity.ai.attributes.Attributes;
import net.minecraft.world.entity.ai.goal.Goal;
import net.minecraft.world.entity.ai.goal.LookAtPlayerGoal;
import net.minecraft.world.entity.ai.goal.target.HurtByTargetGoal;
import net.minecraft.world.entity.ai.goal.target.NearestAttackableTargetGoal;
import net.minecraft.world.entity.monster.Monster;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.level.ClipContext;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.LevelAccessor;
import net.minecraft.world.level.ServerLevelAccessor;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.HitResult;
import net.minecraft.world.phys.Vec3;
import org.jetbrains.annotations.Nullable;

import java.util.ArrayList;
import java.util.EnumSet;
import java.util.List;

public class InquisitoriumPatrollerEntity extends ECFlyingMonster {

    public static final int NEARBY_RADIUS = 48;
    public static final int CAST_POSE_TICKS = 12;
    public static final int WANDER_MAX_ALTITUDE = 6;
    public static final float DESTROYER_SPEED = 1.0F;
    public static final float DESTROYER_INACCURACY = 1.0F;

    private static final EntityDataAccessor<Boolean> DATA_CASTING = SynchedEntityData.defineId(InquisitoriumPatrollerEntity.class,
            EntityDataSerializers.BOOLEAN);
    private static final String TAG_DESTROYER_COOLDOWN = "destroyer_cooldown";
    private static final String TAG_STRIKE_COOLDOWN = "strike_cooldown";

    private int destroyerCooldown = 40;
    private int strikeCooldown = 60;
    private int castTicks;
    private int pendingStrikes;
    private int strikeGap;
    @Nullable
    private PatrollerDestroyerEntity destroyer;
    private final List<OrbitalStrikeEntity> strikes = new ArrayList<>();

    public InquisitoriumPatrollerEntity(EntityType<? extends InquisitoriumPatrollerEntity> type, Level level) {
        super(type, level);
        this.xpReward = 8;
    }

    public static AttributeSupplier.Builder createAttributes() {
        PatrollerValues defaults = ECHoannaNativesC.Config.PATROLLER_DEFAULTS;
        return Monster.createMonsterAttributes()
                .add(Attributes.MAX_HEALTH, defaults.maxHealth())
                .add(Attributes.ARMOR, defaults.armor())
                .add(Attributes.ATTACK_DAMAGE, defaults.strikeDamage())
                .add(Attributes.MOVEMENT_SPEED, 0.3D)
                .add(Attributes.FLYING_SPEED, 0.3D)
                .add(Attributes.FOLLOW_RANGE, 32D);
    }

    // 自然刷怪通过时预订一个名额，刷怪笼只比不预订，同 MobSpawnRules.capped
    public static boolean checkPatrollerSpawnRules(EntityType<InquisitoriumPatrollerEntity> type, ServerLevelAccessor level, MobSpawnType reason,
                                                   BlockPos pos, RandomSource random) {
        if (!Monster.checkAnyLightMonsterSpawnRules(type, level, reason, pos, random)) {
            return false;
        }
        boolean darkness = HoannaSpawnHooks.darknessActive(level.getLevel());
        int radius = darkness ? HoannaSpawnHooks.CALAMITY_RADIUS : NEARBY_RADIUS;
        int cap = darkness ? ECHoannaNativesC.Config.spawns().darknessPatrollerMaxNearby() : ECHoannaNativesC.Config.patroller().nearbyCap();
        if (reason == MobSpawnType.SPAWNER) {
            return MobSpawnRules.nearbyCount(level, type, pos, radius) < cap;
        }
        return MobSpawnRules.tryReserve(level, type, pos, radius, cap);
    }

    // Monster 的走向价值在亮处为负，不放开的话白天露天、灯铺得亮的地方都刷不出巡卫。
    // 不改 getWalkTargetValue：它还管寻路挑落脚点，改了影响面更大。
    @Override
    public boolean checkSpawnRules(LevelAccessor level, MobSpawnType reason) {
        return true;
    }

    @Override
    protected void defineSynchedData(SynchedEntityData.Builder builder) {
        super.defineSynchedData(builder);
        builder.define(DATA_CASTING, false);
    }

    public void applyConfiguredAttributes() {
        PatrollerValues cfg = ECHoannaNativesC.Config.patroller();
        setBase(Attributes.MAX_HEALTH, cfg.maxHealth());
        setBase(Attributes.ARMOR, cfg.armor());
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

    // 全息投影是非近战 ÷4，巡卫减成 ÷2
    @Override
    public boolean hasTrait(TagKey<EntityType<?>> trait) {
        return trait == MobWeakness.RESISTS_PROJECTILE || super.hasTrait(trait);
    }

    public boolean isCasting() {
        return entityData.get(DATA_CASTING);
    }

    @Nullable
    public PatrollerDestroyerEntity shootDestroyer(LivingEntity target) {
        if (!(level() instanceof ServerLevel server) || (destroyer != null && !destroyer.isRemoved())) {
            return null;
        }
        PatrollerDestroyerEntity shot = PatrollerDestroyerEntity.shoot(server, this, target, DESTROYER_SPEED, DESTROYER_INACCURACY);
        destroyer = shot;
        if (shot != null) {
            playSound(ECHoannaNativesC.SOUND_PATROLLER_SHOOT.get(), 0.8F, 1F);
            pose();
        }
        return shot;
    }

    public int activeStrikes() {
        strikes.removeIf(OrbitalStrikeEntity::isRemoved);
        return strikes.size();
    }

    @Nullable
    public OrbitalStrikeEntity markTarget(LivingEntity target) {
        if (!(level() instanceof ServerLevel server) || !isSkillTarget(target)) {
            return null;
        }
        PatrollerValues cfg = ECHoannaNativesC.Config.patroller();
        if (activeStrikes() >= cfg.maxStrikes()) {
            return null;
        }
        OrbitalStrikeEntity strike = OrbitalStrikeEntity.spawn(server, target.position(), (float) cfg.strikeDamage(), 1F, cfg.strikeWarning(),
                this, this::isSkillTarget);
        if (strike != null) {
            strikes.add(strike);
            playSound(ECHoannaNativesC.SOUND_PATROLLER_MARK.get(), 1F, 1F);
            pose();
        }
        return strike;
    }

    public void beginMarking(LivingEntity target) {
        markTarget(target);
        if (isElite()) {
            PatrollerValues cfg = ECHoannaNativesC.Config.patroller();
            pendingStrikes = Math.max(0, cfg.eliteStrikes() - 1);
            strikeGap = cfg.eliteStrikeGap();
        }
    }

    public int pendingStrikes() {
        return pendingStrikes;
    }

    public void tickTimers() {
        if (destroyerCooldown > 0) {
            destroyerCooldown--;
        }
        if (strikeCooldown > 0) {
            strikeCooldown--;
        }
        if (castTicks > 0 && --castTicks == 0) {
            entityData.set(DATA_CASTING, false);
        }
        if (pendingStrikes > 0 && --strikeGap <= 0) {
            LivingEntity target = getTarget();
            if (target != null && isSkillTarget(target)) {
                markTarget(target);
                pendingStrikes--;
                strikeGap = ECHoannaNativesC.Config.patroller().eliteStrikeGap();
            } else {
                pendingStrikes = 0;
            }
        }
    }

    private void pose() {
        castTicks = CAST_POSE_TICKS;
        entityData.set(DATA_CASTING, true);
    }

    @Override
    protected void customServerAiStep() {
        super.customServerAiStep();
        tickTimers();
    }

    @Override
    public void aiStep() {
        super.aiStep();
        if (level().isClientSide && random.nextInt(isElite() ? 3 : 6) == 0) {
            level().addParticle(ParticleTypes.END_ROD, getRandomX(0.4D), getY(0.2D + random.nextDouble() * 0.6D), getRandomZ(0.4D),
                    0D, -0.02D, 0D);
        }
    }

    @Nullable
    public Vec3 hoverPoint(LivingEntity target) {
        double current = Math.atan2(getZ() - target.getZ(), getX() - target.getX());
        for (int i = 0; i < 6; i++) {
            double angle = current + (random.nextDouble() - 0.5D) * Math.PI;
            double radius = 5D + random.nextDouble() * 4D;
            Vec3 dest = new Vec3(target.getX() + Math.cos(angle) * radius, target.getY() + 2D + random.nextDouble() * 2D,
                    target.getZ() + Math.sin(angle) * radius);
            if (canFlyTo(dest)) {
                return dest;
            }
        }
        return null;
    }

    public boolean canFlyTo(Vec3 dest) {
        if (!level().isLoaded(BlockPos.containing(dest))) {
            return false;
        }
        AABB box = getBoundingBox().move(dest.subtract(position()));
        if (!level().noCollision(this, box) || level().containsAnyLiquid(box)) {
            return false;
        }
        double mid = getBbHeight() / 2D;
        return level().clip(new ClipContext(position().add(0D, mid, 0D), dest.add(0D, mid, 0D), ClipContext.Block.COLLIDER,
                ClipContext.Fluid.NONE, this)).getType() == HitResult.Type.MISS;
    }

    @Override
    protected void registerGoals() {
        goalSelector.addGoal(2, new AttackGoal());
        goalSelector.addGoal(7, new WanderGoal());
        goalSelector.addGoal(8, new LookAtPlayerGoal(this, Player.class, 8F));
        targetSelector.addGoal(1, new HurtByTargetGoal(this, InquisitoriumPatrollerEntity.class).setAlertOthers());
        targetSelector.addGoal(2, new NearestAttackableTargetGoal<>(this, Player.class, true));
    }

    @Override
    protected SoundEvent getAmbientSound() {
        return ECHoannaNativesC.SOUND_PATROLLER_AMBIENT.get();
    }

    @Override
    protected SoundEvent getHurtSound(DamageSource source) {
        return ECHoannaNativesC.SOUND_PATROLLER_HURT.get();
    }

    @Override
    protected SoundEvent getDeathSound() {
        return ECHoannaNativesC.SOUND_PATROLLER_DEATH.get();
    }

    @Override
    protected float getSoundVolume() {
        return 0.6F;
    }

    @Override
    public void addAdditionalSaveData(CompoundTag tag) {
        super.addAdditionalSaveData(tag);
        tag.putInt(TAG_DESTROYER_COOLDOWN, destroyerCooldown);
        tag.putInt(TAG_STRIKE_COOLDOWN, strikeCooldown);
    }

    @Override
    public void readAdditionalSaveData(CompoundTag tag) {
        super.readAdditionalSaveData(tag);
        destroyerCooldown = Math.max(0, tag.getInt(TAG_DESTROYER_COOLDOWN));
        strikeCooldown = Math.max(0, tag.getInt(TAG_STRIKE_COOLDOWN));
    }

    private final class AttackGoal extends Goal {
        private int repositionTicks;

        AttackGoal() {
            setFlags(EnumSet.of(Flag.MOVE, Flag.LOOK));
        }

        @Override
        public boolean canUse() {
            LivingEntity target = getTarget();
            return target != null && target.isAlive() && canAttack(target);
        }

        @Override
        public boolean canContinueToUse() {
            return canUse();
        }

        @Override
        public boolean requiresUpdateEveryTick() {
            return true;
        }

        @Override
        public void start() {
            repositionTicks = 0;
        }

        @Override
        public void tick() {
            LivingEntity target = getTarget();
            if (target == null) {
                return;
            }
            getLookControl().setLookAt(target, 30F, 30F);
            if (--repositionTicks <= 0) {
                Vec3 dest = hoverPoint(target);
                if (dest != null) {
                    getMoveControl().setWantedPosition(dest.x, dest.y, dest.z, 1D);
                }
                repositionTicks = 30 + random.nextInt(31);
            }
            PatrollerValues cfg = ECHoannaNativesC.Config.patroller();
            double distSq = distanceToSqr(target);
            boolean sees = getSensing().hasLineOfSight(target);
            if (cfg.destroyerInterval() > 0 && destroyerCooldown <= 0 && sees
                    && distSq <= (double) cfg.destroyerRange() * cfg.destroyerRange()) {
                shootDestroyer(target);
                destroyerCooldown = cfg.destroyerInterval();
            }
            if (cfg.strikeInterval() > 0 && strikeCooldown <= 0 && pendingStrikes <= 0 && sees
                    && distSq <= (double) cfg.strikeRange() * cfg.strikeRange()) {
                beginMarking(target);
                strikeCooldown = cfg.strikeInterval();
            }
        }
    }

    private final class WanderGoal extends Goal {

        WanderGoal() {
            setFlags(EnumSet.of(Flag.MOVE));
        }

        @Override
        public boolean canUse() {
            return getTarget() == null && !getMoveControl().hasWanted() && random.nextInt(reducedTickDelay(40)) == 0;
        }

        @Override
        public boolean canContinueToUse() {
            return false;
        }

        @Override
        public void start() {
            for (int i = 0; i < 6; i++) {
                Vec3 dest = position().add((random.nextDouble() - 0.5D) * 12D, (random.nextDouble() - 0.5D) * 4D, (random.nextDouble() - 0.5D) * 12D);
                if (canFlyTo(dest) && nearGround(dest)) {
                    getMoveControl().setWantedPosition(dest.x, dest.y, dest.z, 0.6D);
                    return;
                }
            }
        }

        private boolean nearGround(Vec3 dest) {
            BlockPos.MutableBlockPos pos = BlockPos.containing(dest).mutable();
            for (int i = 0; i <= WANDER_MAX_ALTITUDE; i++) {
                if (!level().getBlockState(pos).getCollisionShape(level(), pos).isEmpty()) {
                    return true;
                }
                pos.move(0, -1, 0);
            }
            return false;
        }
    }
}
