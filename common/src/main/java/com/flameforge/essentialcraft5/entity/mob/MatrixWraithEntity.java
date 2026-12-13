package com.flameforge.essentialcraft5.entity.mob;

import com.flameforge.essentialcraft5.entity.MRUPresenceEntity;
import com.flameforge.essentialcraft5.entity.MRUPresenceIndex;
import com.flameforge.essentialcraft5.entity.anim.MobAnimStates;
import com.flameforge.essentialcraft5.registry.ECWildMobs;
import com.flameforge.essentialcraft5.util.SpawnOrigin;
import com.flameforge.essentialcraft5.util.SpawnOrigin.Origin;
import net.minecraft.core.BlockPos;
import net.minecraft.core.particles.DustParticleOptions;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.sounds.SoundEvent;
import net.minecraft.sounds.SoundSource;
import net.minecraft.tags.TagKey;
import net.minecraft.util.RandomSource;
import net.minecraft.world.DifficultyInstance;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.MobSpawnType;
import net.minecraft.world.entity.SpawnGroupData;
import net.minecraft.world.entity.ai.attributes.AttributeSupplier;
import net.minecraft.world.entity.ai.attributes.Attributes;
import net.minecraft.world.entity.ai.goal.FloatGoal;
import net.minecraft.world.entity.ai.goal.LookAtPlayerGoal;
import net.minecraft.world.entity.ai.goal.MeleeAttackGoal;
import net.minecraft.world.entity.ai.goal.RandomLookAroundGoal;
import net.minecraft.world.entity.ai.goal.WaterAvoidingRandomStrollGoal;
import net.minecraft.world.entity.ai.goal.target.HurtByTargetGoal;
import net.minecraft.world.entity.ai.goal.target.NearestAttackableTargetGoal;
import net.minecraft.world.entity.monster.Monster;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.ServerLevelAccessor;
import net.minecraft.world.level.pathfinder.BlockPathTypes;
import net.minecraft.world.level.pathfinder.WalkNodeEvaluator;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;
import net.minecraftforge.event.ForgeEventFactory;
import net.minecraftforge.event.entity.EntityTeleportEvent;
import org.jetbrains.annotations.Nullable;
import org.joml.Vector3f;

// 真的进了世界（EntityJoinLevelEvent 最低优先级、没被取消）才抽聚集体，生成被取消的不抽；被稳定器压着的聚集体不招游魂、不被抽。
// 精英闪现走 EntityTeleportEvent.EnderEntity，插件拦得到。
public class MatrixWraithEntity extends ECMonster {

    public static final int ANIM_ATTACK = 0;
    public static final int ANIM_BLINK_OUT = 1;
    public static final int ANIM_BLINK_IN = 2;

    public static final int BLINK_WINDUP = 10;
    public static final double BLINK_DISTANCE = 2D;
    public static final int PER_PRESENCE_RADIUS = 32;

    private static final Vector3f MATRIX_PURPLE = new Vector3f(0.72F, 0.36F, 1F);

    public final MobAnimStates anims = new MobAnimStates(3).channel(ANIM_BLINK_OUT, 1).channel(ANIM_BLINK_IN, 1);

    private boolean pendingDrain;
    private int blinkCooldown = 60;
    private int blinkWindup;

    public MatrixWraithEntity(EntityType<? extends MatrixWraithEntity> type, Level level) {
        super(type, level);
        xpReward = 8;
    }

    public static AttributeSupplier.Builder createAttributes() {
        return Monster.createMonsterAttributes()
                .add(Attributes.MAX_HEALTH, 26D)
                .add(Attributes.ARMOR, 2D)
                .add(Attributes.MOVEMENT_SPEED, 0.26D)
                .add(Attributes.ATTACK_DAMAGE, 4D)
                .add(Attributes.FOLLOW_RANGE, 32D);
    }

    @Override
    public boolean hasTrait(TagKey<EntityType<?>> trait) {
        return trait == MobWeakness.RESISTS_PROJECTILE || super.hasTrait(trait);
    }

    public static boolean checkWraithSpawnRules(EntityType<MatrixWraithEntity> type, ServerLevelAccessor level, MobSpawnType reason,
                                                BlockPos pos, RandomSource random) {
        return Monster.checkMonsterSpawnRules(type, level, reason, pos, random) && roomNearAnchor(level.getLevel(), pos);
    }

    @Nullable
    public static MRUPresenceEntity anchorFor(Level level, BlockPos pos) {
        return MRUPresenceIndex.nearest(level, Vec3.atCenterOf(pos), ECWildMobs.Config.wraithPresenceRadius(),
                ECWildMobs.Config.wraithMinPresenceMru(), true);
    }

    public static boolean roomNearAnchor(ServerLevel level, BlockPos pos) {
        int max = ECWildMobs.Config.wraithMaxPerPresence();
        if (max <= 0) {
            return false;
        }
        MRUPresenceEntity anchor = anchorFor(level, pos);
        return anchor != null && countNear(level, anchor) < max;
    }

    public static int countNear(ServerLevel level, Entity anchor) {
        double radiusSq = (double) PER_PRESENCE_RADIUS * PER_PRESENCE_RADIUS;
        return level.getEntities(ECWildMobs.MATRIX_WRAITH.get(), anchor.getBoundingBox().inflate(PER_PRESENCE_RADIUS),
                wraith -> wraith.isAlive() && wraith.distanceToSqr(anchor) <= radiusSq).size();
    }

    // 自然刷出的只可能是聚集体招来的，来源改记「事件」
    @Nullable
    @Override
    @SuppressWarnings("deprecation")
    public SpawnGroupData finalizeSpawn(ServerLevelAccessor level, DifficultyInstance difficulty, MobSpawnType reason,
                                        @Nullable SpawnGroupData spawnData, @Nullable CompoundTag dataTag) {
        if (reason == MobSpawnType.NATURAL && SpawnOrigin.of(this) == Origin.NATURAL) {
            SpawnOrigin.set(this, Origin.EVENT);
            pendingDrain = true;
        }
        return super.finalizeSpawn(level, difficulty, reason, spawnData, dataTag);
    }

    public int drainAnchorOnJoin(ServerLevel level) {
        if (!pendingDrain) {
            return 0;
        }
        pendingDrain = false;
        int want = ECWildMobs.Config.wraithDrainMru();
        MRUPresenceEntity anchor = anchorFor(level, blockPosition());
        if (want <= 0 || anchor == null) {
            return 0;
        }
        int drawn = anchor.getStorage().extractMRU(Math.min(want, anchor.getMRU()), true);
        if (drawn > 0) {
            level.sendParticles(new DustParticleOptions(MATRIX_PURPLE, 1.2F), anchor.getX(), anchor.getY(), anchor.getZ(), 12, 0.4D, 0.4D, 0.4D, 0.02D);
            level.playSound(null, getX(), getY(), getZ(), ECWildMobs.WRAITH_DRAIN.get(), SoundSource.HOSTILE, 0.8F, 1F);
        }
        return drawn;
    }

    public void markPendingDrain() {
        pendingDrain = true;
    }

    @Override
    public int getMaxSpawnClusterSize() {
        return 1;
    }

    @Override
    protected void registerGoals() {
        goalSelector.addGoal(1, new FloatGoal(this));
        goalSelector.addGoal(2, new MeleeAttackGoal(this, 1.0D, false));
        goalSelector.addGoal(6, new WaterAvoidingRandomStrollGoal(this, 0.8D));
        goalSelector.addGoal(7, new LookAtPlayerGoal(this, Player.class, 8F));
        goalSelector.addGoal(8, new RandomLookAroundGoal(this));
        targetSelector.addGoal(1, new HurtByTargetGoal(this));
        targetSelector.addGoal(2, new NearestAttackableTargetGoal<>(this, Player.class, 10, true, false, null));
    }

    @Override
    public boolean doHurtTarget(Entity target) {
        anims.play(this, ANIM_ATTACK);
        return super.doHurtTarget(target);
    }

    @Override
    public void handleEntityEvent(byte id) {
        if (!anims.handle(id, tickCount)) {
            super.handleEntityEvent(id);
        }
    }

    @Override
    protected void customServerAiStep() {
        super.customServerAiStep();
        if (!isElite()) {
            return;
        }
        LivingEntity target = getTarget();
        if (blinkWindup > 0) {
            if (--blinkWindup == 0) {
                if (target == null || !tryBlinkBehind(target)) {
                    anims.play(this, ANIM_BLINK_IN);
                }
                blinkCooldown = ECWildMobs.Config.wraithBlinkCooldown();
            }
            return;
        }
        if (blinkCooldown > 0) {
            blinkCooldown--;
            return;
        }
        if (target != null && isSkillTarget(target) && getSensing().hasLineOfSight(target)) {
            double distSq = distanceToSqr(target);
            if (distSq > 9D && distSq < 256D) {
                blinkWindup = BLINK_WINDUP;
                anims.play(this, ANIM_BLINK_OUT);
                if (level() instanceof ServerLevel server) {
                    server.sendParticles(new DustParticleOptions(MATRIX_PURPLE, 1F), getX(), getY(1D), getZ(), 10, 0.3D, 0.6D, 0.3D, 0.01D);
                }
            }
        }
    }

    public boolean tryBlinkBehind(LivingEntity target) {
        if (!(level() instanceof ServerLevel server)) {
            return false;
        }
        Vec3 facing = target.getViewVector(1F).multiply(1D, 0D, 1D);
        if (facing.lengthSqr() < 1.0E-4D) {
            facing = target.position().subtract(position()).multiply(1D, 0D, 1D);
        }
        if (facing.lengthSqr() < 1.0E-4D) {
            return false;
        }
        Vec3 behind = target.position().subtract(facing.normalize().scale(BLINK_DISTANCE));
        for (int dy : new int[]{0, 1, -1}) {
            Vec3 dest = new Vec3(behind.x, Math.floor(behind.y) + dy, behind.z);
            if (!standable(server, dest)) {
                continue;
            }
            EntityTeleportEvent.EnderEntity event = ForgeEventFactory.onEnderTeleport(this, dest.x, dest.y, dest.z);
            if (event.isCanceled()) {
                return false;
            }
            Vec3 from = position();
            teleportTo(event.getTargetX(), event.getTargetY(), event.getTargetZ());
            getNavigation().stop();
            lookAt(target, 180F, 180F);
            anims.play(this, ANIM_BLINK_IN);
            server.sendParticles(ParticleTypes.REVERSE_PORTAL, from.x, from.y + 1D, from.z, 16, 0.3D, 0.6D, 0.3D, 0.05D);
            server.sendParticles(new DustParticleOptions(MATRIX_PURPLE, 1.2F), getX(), getY(1D), getZ(), 16, 0.3D, 0.6D, 0.3D, 0.02D);
            server.playSound(null, from.x, from.y, from.z, ECWildMobs.WRAITH_BLINK.get(), SoundSource.HOSTILE, 0.9F, 1F);
            server.playSound(null, getX(), getY(), getZ(), ECWildMobs.WRAITH_BLINK.get(), SoundSource.HOSTILE, 0.9F, 1F);
            return true;
        }
        return false;
    }

    private boolean standable(ServerLevel level, Vec3 feet) {
        BlockPos pos = BlockPos.containing(feet);
        if (!level.hasChunkAt(pos) || level.getBlockState(pos.below()).getCollisionShape(level, pos.below()).isEmpty()) {
            return false;
        }
        AABB box = getDimensions(getPose()).makeBoundingBox(feet);
        if (!level.noCollision(this, box) || level.containsAnyLiquid(box)) {
            return false;
        }
        BlockPathTypes ground = WalkNodeEvaluator.getBlockPathTypeStatic(level, pos.mutable());
        return ground != BlockPathTypes.DAMAGE_FIRE && ground != BlockPathTypes.DAMAGE_OTHER && ground != BlockPathTypes.LAVA
                && ground != BlockPathTypes.DANGER_FIRE && ground != BlockPathTypes.DANGER_OTHER && ground != BlockPathTypes.DAMAGE_CAUTIOUS;
    }

    @Override
    public void tick() {
        super.tick();
        if (level().isClientSide && random.nextInt(4) == 0) {
            level().addParticle(new DustParticleOptions(MATRIX_PURPLE, 0.7F), getRandomX(0.5D), getY() + random.nextDouble() * 0.6D,
                    getRandomZ(0.5D), 0D, 0.01D, 0D);
        }
    }

    @Override
    protected SoundEvent getAmbientSound() {
        return ECWildMobs.WRAITH_AMBIENT.get();
    }

    @Override
    protected SoundEvent getHurtSound(DamageSource source) {
        return ECWildMobs.WRAITH_HURT.get();
    }

    @Override
    protected SoundEvent getDeathSound() {
        return ECWildMobs.WRAITH_DEATH.get();
    }
}
