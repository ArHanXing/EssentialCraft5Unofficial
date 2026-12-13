package com.flameforge.essentialcraft5.entity.mob.hoanna;

import com.flameforge.essentialcraft5.entity.anim.MobAnimStates;
import com.flameforge.essentialcraft5.entity.mob.ECFlyingMonster;
import com.flameforge.essentialcraft5.entity.mob.MobSpawnRules;
import com.flameforge.essentialcraft5.entity.mob.MobWeakness;
import com.flameforge.essentialcraft5.hoanna.HoannaSpawnHooks;
import com.flameforge.essentialcraft5.hoanna.event.HoannaEvent;
import com.flameforge.essentialcraft5.hoanna.event.HoannaEvents;
import com.flameforge.essentialcraft5.network.S2CGunBeamPacket;
import com.flameforge.essentialcraft5.registry.ECDamageTypes;
import com.flameforge.essentialcraft5.registry.ECHoannaNativesA;
import com.flameforge.essentialcraft5.registry.ECHoannaNativesA.Config.PrismValues;
import com.flameforge.essentialcraft5.registry.ECHoannaNativesC;
import net.minecraft.core.Holder;
import net.minecraft.core.BlockPos;
import net.minecraft.core.particles.DustParticleOptions;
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
import net.minecraft.world.entity.MobCategory;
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
import net.minecraft.world.level.ServerLevelAccessor;
import net.minecraft.world.level.biome.MobSpawnSettings;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.HitResult;
import net.minecraft.world.phys.Vec3;
import org.jetbrains.annotations.Nullable;
import org.joml.Vector3f;

import java.util.ArrayList;
import java.util.EnumSet;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Optional;
import java.util.Set;

public class ManaPrismEntity extends ECFlyingMonster {

    public static final int ANIM_LOCK = 0;
    public static final int ANIM_FIRE = 1;

    // 只比射线粗一点，横移半步就躲开
    public static final double BEAM_RADIUS = 0.15D;
    // 枪械光束包的 balance 值，3 = 魔力，品红
    public static final int BEAM_COLOR = 3;
    public static final int WANDER_MAX_ALTITUDE = 5;

    private static final String TAG_LOCK_COOLDOWN = "lock_cooldown";

    private static final EntityDataAccessor<Integer> DATA_LOCK = SynchedEntityData.defineId(ManaPrismEntity.class, EntityDataSerializers.INT);
    private static final EntityDataAccessor<Vector3f> DATA_LOCK_DIR = SynchedEntityData.defineId(ManaPrismEntity.class, EntityDataSerializers.VECTOR3);

    private static final Vector3f LOCK_COLOR = new Vector3f(0.88F, 0.45F, 1F);

    public final MobAnimStates anims = new MobAnimStates(2).channel(ANIM_LOCK, 1).channel(ANIM_FIRE, 1);

    private int lockTicks;
    private int lockCooldown = 40;
    @Nullable
    private Vec3 lockDir;

    public ManaPrismEntity(EntityType<? extends ManaPrismEntity> type, Level level) {
        super(type, level);
        this.xpReward = 10;
    }

    public static AttributeSupplier.Builder createAttributes() {
        PrismValues defaults = ECHoannaNativesA.Config.PRISM_DEFAULTS;
        return Monster.createMonsterAttributes()
                .add(Attributes.MAX_HEALTH, defaults.maxHealth())
                .add(Attributes.ARMOR, defaults.armor())
                .add(Attributes.ATTACK_DAMAGE, defaults.beamDamage())
                .add(Attributes.MOVEMENT_SPEED, 0.3D)
                .add(Attributes.FLYING_SPEED, 0.3D)
                .add(Attributes.FOLLOW_RANGE, 24.0D);
    }

    public static boolean checkPrismSpawnRules(EntityType<ManaPrismEntity> type, ServerLevelAccessor level, MobSpawnType reason, BlockPos pos,
                                               RandomSource random) {
        return Monster.checkMonsterSpawnRules(type, level, reason, pos, random);
    }

    // 地脉风暴追加的那一条和 HoannaSpawnHooks 在刷怪表那一级的闸用同一半径、同一上限，一次组刷 1~2 只也不会越过它。
    // 魔力、冰冻腐化之地本来就刷棱晶，风暴里照平时的上限；刷怪笼来问的只比数、不预订。
    public static boolean checkPrismSpawnRulesCapped(EntityType<ManaPrismEntity> type, ServerLevelAccessor level, MobSpawnType reason, BlockPos pos,
                                                     RandomSource random) {
        return checkPrismSpawnRules(type, level, reason, pos, random) && nearbyCapAllows(type, level, reason, pos);
    }

    public static boolean nearbyCapAllows(EntityType<?> type, ServerLevelAccessor level, MobSpawnType reason, BlockPos pos) {
        boolean stormExtra = stormExtraSpawn(level.getLevel(), pos, type);
        int radius = stormExtra ? HoannaSpawnHooks.CALAMITY_RADIUS : ECHoannaNativesA.PRISM_NEARBY_RADIUS;
        int cap = stormExtra ? ECHoannaNativesC.Config.spawns().stormPrismMaxNearby() : ECHoannaNativesA.Config.prism().nearbyCap();
        if (reason == MobSpawnType.SPAWNER) {
            return cap > 0 && MobSpawnRules.nearbyCount(level, type, pos, radius) < cap;
        }
        return MobSpawnRules.tryReserve(level, type, pos, radius, cap);
    }

    public static boolean stormExtraSpawn(ServerLevel level, BlockPos pos, EntityType<?> type) {
        if (level == null || !HoannaEvents.isActive(level, HoannaEvent.LEY_STORM)) {
            return false;
        }
        for (MobSpawnSettings.SpawnerData data : level.getBiome(pos).value().getMobSettings().getMobs(MobCategory.MONSTER).unwrap()) {
            if (data.type == type) {
                return false;
            }
        }
        return true;
    }

    @Override
    protected void defineSynchedData(SynchedEntityData.Builder builder) {
        super.defineSynchedData(builder);
        builder.define(DATA_LOCK, 0);
        builder.define(DATA_LOCK_DIR, new Vector3f(0F, 0F, 1F));
    }

    public void applyConfiguredAttributes() {
        PrismValues cfg = ECHoannaNativesA.Config.prism();
        setBase(Attributes.MAX_HEALTH, cfg.maxHealth());
        setBase(Attributes.ARMOR, cfg.armor());
        setBase(Attributes.ATTACK_DAMAGE, cfg.beamDamage());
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
    public boolean hasTrait(TagKey<EntityType<?>> trait) {
        return trait == MobWeakness.WEAK_TO_MELEE || trait == MobWeakness.RESISTS_PROJECTILE || super.hasTrait(trait);
    }

    @Override
    protected void registerGoals() {
        goalSelector.addGoal(2, new AttackGoal());
        goalSelector.addGoal(7, new WanderGoal());
        goalSelector.addGoal(8, new LookAtPlayerGoal(this, Player.class, 8F));
        targetSelector.addGoal(1, new HurtByTargetGoal(this));
        targetSelector.addGoal(2, new NearestAttackableTargetGoal<>(this, Player.class, true));
    }

    @Override
    protected void customServerAiStep() {
        super.customServerAiStep();
        if (lockCooldown > 0) {
            lockCooldown--;
        }
    }

    @Override
    public void aiStep() {
        super.aiStep();
        if (level().isClientSide && entityData.get(DATA_LOCK) > 0 && tickCount % 2 == 0) {
            drawLockPreview();
        }
    }

    private void drawLockPreview() {
        Vector3f d = entityData.get(DATA_LOCK_DIR);
        Vec3 dir = new Vec3(d.x(), d.y(), d.z());
        if (dir.lengthSqr() < 1.0E-6D) {
            return;
        }
        Vec3 from = beamOrigin();
        Vec3 far = from.add(dir.normalize().scale(ECHoannaNativesA.Config.prism().beamRange()));
        BlockHitResult block = level().clip(new ClipContext(from, far, ClipContext.Block.COLLIDER, ClipContext.Fluid.NONE, this));
        Vec3 end = block.getType() == HitResult.Type.MISS ? far : block.getLocation();
        DustParticleOptions dust = new DustParticleOptions(LOCK_COLOR, 0.6F);
        for (int i = 0; i < 5; i++) {
            Vec3 at = from.lerp(end, random.nextDouble());
            level().addParticle(dust, at.x, at.y, at.z, 0D, 0D, 0D);
        }
        for (int i = 0; i < 3; i++) {
            level().addParticle(dust, end.x + (random.nextDouble() - 0.5D) * 0.4D, end.y + (random.nextDouble() - 0.5D) * 0.4D,
                    end.z + (random.nextDouble() - 0.5D) * 0.4D, 0D, 0D, 0D);
        }
    }

    public Vec3 beamOrigin() {
        return position().add(0D, getBbHeight() * 0.5D, 0D);
    }

    public boolean canLockOn(LivingEntity target) {
        if (lockCooldown > 0 || lockTicks > 0 || !isSkillTarget(target)) {
            return false;
        }
        double range = ECHoannaNativesA.Config.prism().beamRange();
        return beamOrigin().distanceToSqr(target.getBoundingBox().getCenter()) <= range * range && getSensing().hasLineOfSight(target);
    }

    public void startLock(LivingEntity target) {
        Vec3 aim = target.getBoundingBox().getCenter().subtract(beamOrigin());
        startLock(aim);
    }

    public void startLock(Vec3 direction) {
        PrismValues cfg = ECHoannaNativesA.Config.prism();
        lockDir = direction.lengthSqr() < 1.0E-8D ? Vec3.directionFromRotation(0F, getYRot()) : direction.normalize();
        lockTicks = cfg.lockTicks();
        lockCooldown = cfg.lockInterval();
        entityData.set(DATA_LOCK, lockTicks);
        entityData.set(DATA_LOCK_DIR, new Vector3f((float) lockDir.x, (float) lockDir.y, (float) lockDir.z));
        anims.play(this, ANIM_LOCK);
        playSound(ECHoannaNativesA.SOUND_PRISM_LOCK.get(), 1F, 1.8F);
    }

    public int lockTicks() {
        return lockTicks;
    }

    @Nullable
    public Vec3 lockDirection() {
        return lockDir;
    }

    public List<Vec3> beamDirections() {
        List<Vec3> out = new ArrayList<>();
        Vec3 dir = lockDir;
        if (dir == null) {
            return out;
        }
        PrismValues cfg = ECHoannaNativesA.Config.prism();
        int beams = isElite() ? Math.max(1, cfg.eliteBeams()) : 1;
        double step = Math.toRadians(cfg.eliteSpread());
        for (int i = 0; i < beams; i++) {
            double offset = (i - (beams - 1) / 2D) * step;
            out.add(dir.yRot((float) offset));
        }
        return out;
    }

    public record BeamTrace(Vec3 end, @Nullable LivingEntity hit) {
    }

    public BeamTrace trace(Vec3 from, Vec3 dir, double range) {
        Vec3 far = from.add(dir.normalize().scale(range));
        BlockHitResult block = level().clip(new ClipContext(from, far, ClipContext.Block.COLLIDER, ClipContext.Fluid.NONE, this));
        Vec3 end = block.getType() == HitResult.Type.MISS ? far : block.getLocation();
        LivingEntity best = null;
        double bestDistance = Double.MAX_VALUE;
        for (LivingEntity entity : level().getEntitiesOfClass(LivingEntity.class, new AABB(from, end).inflate(1D), this::isSkillTarget)) {
            AABB box = entity.getBoundingBox().inflate(BEAM_RADIUS);
            double distance;
            if (box.contains(from)) {
                distance = 0D;
            } else {
                Optional<Vec3> crossing = box.clip(from, end);
                if (crossing.isEmpty()) {
                    continue;
                }
                distance = from.distanceToSqr(crossing.get());
            }
            if (distance < bestDistance) {
                bestDistance = distance;
                best = entity;
            }
        }
        return new BeamTrace(end, best);
    }

    public List<LivingEntity> fireBeams() {
        List<LivingEntity> damaged = new ArrayList<>();
        List<Vec3> dirs = beamDirections();
        lockTicks = 0;
        lockDir = null;
        entityData.set(DATA_LOCK, 0);
        if (dirs.isEmpty() || !(level() instanceof ServerLevel server)) {
            return damaged;
        }
        PrismValues cfg = ECHoannaNativesA.Config.prism();
        Vec3 from = beamOrigin();
        Set<LivingEntity> struck = new LinkedHashSet<>();
        for (Vec3 dir : dirs) {
            BeamTrace beam = trace(from, dir, cfg.beamRange());
            S2CGunBeamPacket.sendAround(server, getId(), from, beam.end(), BEAM_COLOR);
            if (beam.hit() != null) {
                struck.add(beam.hit());
            }
        }
        anims.play(this, ANIM_FIRE);
        playSound(ECHoannaNativesA.SOUND_PRISM_SHOOT.get(), 1F, 1.2F + random.nextFloat() * 0.2F);
        for (LivingEntity target : struck) {
            float damage = (float) (cfg.beamDamage() + target.getMaxHealth() * cfg.beamHealthPercent());
            if (target.hurt(ECDamageTypes.mobBolt(this), damage)) {
                damaged.add(target);
            }
        }
        return damaged;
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

    @Nullable
    public Vec3 keepDistancePoint(LivingEntity target) {
        PrismValues cfg = ECHoannaNativesA.Config.prism();
        double current = Math.atan2(getZ() - target.getZ(), getX() - target.getX());
        for (int i = 0; i < 6; i++) {
            double angle = current + (random.nextDouble() - 0.5D) * Math.PI * 0.8D;
            double radius = cfg.keepMin() + random.nextDouble() * Math.max(0D, cfg.keepMax() - cfg.keepMin());
            Vec3 dest = new Vec3(target.getX() + Math.cos(angle) * radius, target.getY() + 1.5D + random.nextDouble() * 2.5D,
                    target.getZ() + Math.sin(angle) * radius);
            if (canFlyTo(dest)) {
                return dest;
            }
        }
        return null;
    }

    @Override
    public void handleEntityEvent(byte id) {
        if (!anims.handle(id, tickCount)) {
            super.handleEntityEvent(id);
        }
    }

    @Override
    protected SoundEvent getAmbientSound() {
        return ECHoannaNativesA.SOUND_PRISM_AMBIENT.get();
    }

    @Override
    protected SoundEvent getHurtSound(DamageSource source) {
        return ECHoannaNativesA.SOUND_PRISM_HURT.get();
    }

    @Override
    protected SoundEvent getDeathSound() {
        return ECHoannaNativesA.SOUND_PRISM_DEATH.get();
    }

    @Override
    public void addAdditionalSaveData(CompoundTag tag) {
        super.addAdditionalSaveData(tag);
        tag.putInt(TAG_LOCK_COOLDOWN, lockCooldown);
    }

    @Override
    public void readAdditionalSaveData(CompoundTag tag) {
        super.readAdditionalSaveData(tag);
        lockCooldown = Math.max(0, tag.getInt(TAG_LOCK_COOLDOWN));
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
            return canUse() || lockTicks > 0;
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
        public void stop() {
            lockTicks = 0;
            lockDir = null;
            entityData.set(DATA_LOCK, 0);
        }

        @Override
        public void tick() {
            if (lockTicks > 0) {
                getMoveControl().setWantedPosition(getX(), getY(), getZ(), 0.2D);
                if (--lockTicks <= 0) {
                    fireBeams();
                } else {
                    entityData.set(DATA_LOCK, lockTicks);
                }
                return;
            }
            LivingEntity target = getTarget();
            if (target == null) {
                return;
            }
            getLookControl().setLookAt(target, 30F, 30F);
            if (--repositionTicks <= 0) {
                Vec3 dest = keepDistancePoint(target);
                if (dest != null) {
                    getMoveControl().setWantedPosition(dest.x, dest.y, dest.z, 1D);
                }
                repositionTicks = 30 + random.nextInt(21);
            }
            if (canLockOn(target)) {
                startLock(target);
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
                Vec3 dest = position().add((random.nextDouble() - 0.5D) * 10D, (random.nextDouble() - 0.5D) * 3D, (random.nextDouble() - 0.5D) * 10D);
                if (canFlyTo(dest) && nearGround(dest)) {
                    getMoveControl().setWantedPosition(dest.x, dest.y, dest.z, 0.5D);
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
