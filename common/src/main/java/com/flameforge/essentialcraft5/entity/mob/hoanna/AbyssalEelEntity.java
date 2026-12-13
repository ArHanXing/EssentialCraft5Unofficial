package com.flameforge.essentialcraft5.entity.mob.hoanna;

import com.flameforge.essentialcraft5.EssentialCraft5;
import com.flameforge.essentialcraft5.entity.anim.MobAnimStates;
import com.flameforge.essentialcraft5.entity.mob.ECMonster;
import com.flameforge.essentialcraft5.registry.ECHoannaNativesB;
import com.flameforge.essentialcraft5.registry.ECHoannaNativesB.Config.EelValues;
import com.flameforge.essentialcraft5.util.SpawnOrigin;
import com.flameforge.essentialcraft5.util.SpawnOrigin.Origin;
import net.minecraft.core.Holder;
import net.minecraft.core.BlockPos;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.sounds.SoundEvent;
import net.minecraft.tags.FluidTags;
import net.minecraft.util.RandomSource;
import net.minecraft.world.DifficultyInstance;
import net.minecraft.world.Difficulty;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.effect.MobEffectInstance;
import net.minecraft.world.effect.MobEffects;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.MobSpawnType;
import net.minecraft.world.entity.MoverType;
import net.minecraft.world.entity.SpawnGroupData;
import net.minecraft.world.entity.ai.attributes.Attribute;
import net.minecraft.world.entity.ai.attributes.AttributeInstance;
import net.minecraft.world.entity.ai.attributes.AttributeSupplier;
import net.minecraft.world.entity.ai.attributes.Attributes;
import net.minecraft.world.entity.ai.control.SmoothSwimmingLookControl;
import net.minecraft.world.entity.ai.control.SmoothSwimmingMoveControl;
import net.minecraft.world.entity.ai.goal.MeleeAttackGoal;
import net.minecraft.world.entity.ai.goal.RandomLookAroundGoal;
import net.minecraft.world.entity.ai.goal.RandomSwimmingGoal;
import net.minecraft.world.entity.ai.goal.TryFindWaterGoal;
import net.minecraft.world.entity.ai.goal.target.HurtByTargetGoal;
import net.minecraft.world.entity.ai.goal.target.NearestAttackableTargetGoal;
import net.minecraft.world.entity.ai.navigation.PathNavigation;
import net.minecraft.world.entity.ai.navigation.WaterBoundPathNavigation;
import net.minecraft.world.entity.monster.Monster;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.level.BlockGetter;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.LevelAccessor;
import net.minecraft.world.level.LevelReader;
import net.minecraft.world.level.ServerLevelAccessor;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;
import net.neoforged.neoforge.common.NeoForgeMod;
import net.neoforged.neoforge.event.EventHooks;
import net.neoforged.neoforge.fluids.FluidType;
import org.jetbrains.annotations.Nullable;

import java.util.ArrayList;
import java.util.List;
import java.util.UUID;

// 生成类别仍是 MONSTER：毒雾钩子 FumeSpawns 只取消水生、被动类别
public class AbyssalEelEntity extends ECMonster {

    public static final int ANIM_BITE = 0;
    public static final int ANIM_DRAG = 1;
    public static final int ANIM_CALL = 2;

    public static final String TAG_MATRIARCH = EssentialCraft5.MODID + ":eel_matriarch";
    private static final String TAG_CALLED = "pack_called";

    public static final double DRAG_BREAK_RANGE = 4D;
    public static final double DRAG_ACCEL = 0.1D;
    public static final double DRAG_RISE_BREAK = 0.05D;
    public static final double CALL_RADIUS = 2.5D;

    public final MobAnimStates anims = new MobAnimStates(3).channel(ANIM_BITE, 1).channel(ANIM_DRAG, 2).channel(ANIM_CALL, 1);

    @Nullable
    private LivingEntity dragTarget;
    private int dragLeft;
    /** 上一刻看到的目标位置：玩家的位置由客户端报上来，服务端那份速度不跟着变，往下拽要按位置差算它实际在怎么动 */
    private Vec3 dragLastPos = Vec3.ZERO;
    private boolean packCalled;
    private int dryTicks;

    public AbyssalEelEntity(EntityType<? extends AbyssalEelEntity> type, Level level) {
        super(type, level);
        this.xpReward = 8;
        this.moveControl = new SmoothSwimmingMoveControl(this, 85, 10, 0.02F, 0.1F, true);
        this.lookControl = new SmoothSwimmingLookControl(this, 10);
    }

    public static AttributeSupplier.Builder createAttributes() {
        EelValues d = ECHoannaNativesB.Config.EEL_DEFAULTS;
        return Monster.createMonsterAttributes()
                .add(Attributes.MAX_HEALTH, d.maxHealth())
                .add(Attributes.ARMOR, d.armor())
                .add(Attributes.ATTACK_DAMAGE, d.biteDamage())
                .add(Attributes.MOVEMENT_SPEED, 1.4D)
                .add(Attributes.FOLLOW_RANGE, 24.0D);
    }

    public static boolean checkEelSpawnRules(EntityType<AbyssalEelEntity> type, ServerLevelAccessor level, MobSpawnType reason, BlockPos pos,
                                             RandomSource random) {
        if (level.getDifficulty() == Difficulty.PEACEFUL || !level.getFluidState(pos).is(FluidTags.WATER)) {
            return false;
        }
        return reason == MobSpawnType.SPAWNER || placeAllowed(level, pos, ECHoannaNativesB.Config.eel());
    }

    // Monster 的走向价值在亮处为负，服主把 min_depth / max_y 调浅时白天的浅水会被拦下
    @Override
    public boolean checkSpawnRules(LevelAccessor level, MobSpawnType reason) {
        if (level.getFluidState(blockPosition()).is(FluidTags.WATER)) {
            return true;
        }
        return super.checkSpawnRules(level, reason);
    }

    // Mob 默认还要求碰撞箱里没有液体，水里的怪不覆盖这个，自然刷怪每次都在这一步被拒
    @Override
    public boolean checkSpawnObstruction(LevelReader level) {
        return level.isUnobstructed(this);
    }

    public static boolean placeAllowed(BlockGetter level, BlockPos pos, EelValues cfg) {
        return inHeightRange(pos.getY(), cfg) && waterDepth(level, pos, cfg.minDepth()) >= cfg.minDepth();
    }

    public static boolean inHeightRange(int y, EelValues cfg) {
        return y >= cfg.minY() && y <= cfg.maxY();
    }

    public static int waterDepth(BlockGetter level, BlockPos pos, int cap) {
        if (!level.getFluidState(pos).is(FluidTags.WATER)) {
            return 0;
        }
        int depth = 1;
        BlockPos.MutableBlockPos cursor = pos.mutable();
        for (int i = 1; depth < cap && i < cap; i++) {
            cursor.setWithOffset(pos, 0, -i, 0);
            if (!level.getFluidState(cursor).is(FluidTags.WATER)) {
                break;
            }
            depth++;
        }
        for (int i = 1; depth < cap && i < cap; i++) {
            cursor.setWithOffset(pos, 0, i, 0);
            if (!level.getFluidState(cursor).is(FluidTags.WATER)) {
                break;
            }
            depth++;
        }
        return depth;
    }

    public void applyConfiguredAttributes() {
        EelValues cfg = ECHoannaNativesB.Config.eel();
        setBase(Attributes.MAX_HEALTH, cfg.maxHealth());
        setBase(Attributes.ARMOR, cfg.armor());
        setBase(Attributes.ATTACK_DAMAGE, cfg.biteDamage());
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
        setAirSupply(getMaxAirSupply());
        setXRot(0F);
        return super.finalizeSpawn(level, difficulty, reason, spawnData);
    }

    @Override
    protected PathNavigation createNavigation(Level level) {
        return new WaterBoundPathNavigation(this, level);
    }

    @Override
    public boolean canDrownInFluidType(FluidType type) {
        return type != NeoForgeMod.WATER_TYPE.value() && super.canDrownInFluidType(type);
    }

    @Override
    public boolean isPushedByFluid() {
        return false;
    }

    @Override
    public int getMaxHeadXRot() {
        return 1;
    }

    @Override
    public int getMaxHeadYRot() {
        return 1;
    }

    @Override
    public void travel(Vec3 input) {
        if (isEffectiveAi() && isInWater()) {
            moveRelative(getSpeed(), input);
            move(MoverType.SELF, getDeltaMovement());
            setDeltaMovement(getDeltaMovement().scale(0.9D));
            if (getTarget() == null) {
                setDeltaMovement(getDeltaMovement().add(0D, -0.005D, 0D));
            }
        } else {
            super.travel(input);
        }
    }

    @Override
    public void aiStep() {
        if (!isInWater() && onGround() && verticalCollision) {
            setDeltaMovement(getDeltaMovement().add((random.nextFloat() * 2F - 1F) * 0.05F, 0.4F, (random.nextFloat() * 2F - 1F) * 0.05F));
            setOnGround(false);
            hasImpulse = true;
            playSound(ECHoannaNativesB.SOUND_EEL_FLOP.get(), getSoundVolume(), getVoicePitch());
        }
        super.aiStep();
    }

    @Override
    protected void registerGoals() {
        goalSelector.addGoal(0, new TryFindWaterGoal(this));
        goalSelector.addGoal(2, new BiteGoal());
        goalSelector.addGoal(4, new RandomSwimmingGoal(this, 1.0D, 10));
        goalSelector.addGoal(8, new RandomLookAroundGoal(this));
        targetSelector.addGoal(1, new HurtByTargetGoal(this));
        targetSelector.addGoal(2, new NearestAttackableTargetGoal<>(this, Player.class, 10, true, false, LivingEntity::isInWater));
    }

    @Override
    protected void customServerAiStep() {
        super.customServerAiStep();
        tickDrag();
        if (!isInWaterOrBubble()) {
            if (++dryTicks >= 20) {
                dryTicks = 0;
                double damage = ECHoannaNativesB.Config.eel().dryDamage();
                if (damage > 0D) {
                    hurt(damageSources().dryOut(), (float) damage);
                }
            }
        } else {
            dryTicks = 0;
        }
    }

    @Override
    public void handleEntityEvent(byte id) {
        if (!anims.handle(id, tickCount)) {
            super.handleEntityEvent(id);
        }
    }

    @Override
    public boolean doHurtTarget(Entity target) {
        boolean hit = super.doHurtTarget(target);
        if (hit && target instanceof LivingEntity living) {
            anims.play(this, ANIM_BITE);
            playSound(ECHoannaNativesB.SOUND_EEL_BITE.get(), 1F, 1F);
            EelValues cfg = ECHoannaNativesB.Config.eel();
            if (isElite() && cfg.eliteSlowTicks() > 0) {
                living.addEffect(new MobEffectInstance(MobEffects.MOVEMENT_SLOWDOWN, cfg.eliteSlowTicks(), 0), this);
            }
            startDrag(living);
        }
        return hit;
    }

    public boolean startDrag(LivingEntity target) {
        int ticks = ECHoannaNativesB.Config.eel().dragTicks();
        if (ticks <= 0 || !isSkillTarget(target) || level().isClientSide) {
            return false;
        }
        dragTarget = target;
        dragLeft = ticks;
        dragLastPos = target.position();
        anims.play(this, ANIM_DRAG);
        return true;
    }

    @Nullable
    public LivingEntity dragTarget() {
        return dragTarget;
    }

    public void tickDrag() {
        LivingEntity target = dragTarget;
        if (target == null) {
            return;
        }
        if (--dragLeft < 0 || !target.isAlive() || target.isRemoved() || target.level() != level() || !isSkillTarget(target)
                || distanceToSqr(target) > DRAG_BREAK_RANGE * DRAG_BREAK_RANGE || target.getY() > dragLastPos.y + DRAG_RISE_BREAK) {
            stopDrag();
            return;
        }
        Vec3 motion = target instanceof Player ? target.position().subtract(dragLastPos) : target.getDeltaMovement();
        pullDown(target, ECHoannaNativesB.Config.eel().dragSpeed(), motion);
        dragLastPos = target.position();
    }

    public void stopDrag() {
        dragTarget = null;
        dragLeft = 0;
    }

    public static boolean pullDown(LivingEntity target, double speed) {
        return pullDown(target, speed, target.getDeltaMovement());
    }

    // 玩家的移动在客户端算，服务端的 getDeltaMovement 停在上一次发过去的值，拿它比会以为已经够快、不再发包，
    // 客户端那边游几下就挣上去了，所以玩家传按位置差算的速度
    public static boolean pullDown(LivingEntity target, double speed, Vec3 motion) {
        if (!(speed > 0D) || !target.isInWater()) {
            return false;
        }
        AABB below = target.getBoundingBox().move(0D, -speed, 0D);
        if (!target.level().noCollision(target, below)) {
            return false;
        }
        double vy = Math.max(Math.min(motion.y, 0D) - DRAG_ACCEL, -speed);
        if (motion.y <= vy) {
            return false;
        }
        target.setDeltaMovement(motion.x, vy, motion.z);
        target.hurtMarked = true;
        return true;
    }

    @Override
    public boolean hurt(DamageSource source, float amount) {
        boolean hurt = super.hurt(source, amount);
        if (hurt && isElite() && !packCalled && !level().isClientSide && isAlive()) {
            packCalled = true;
            LivingEntity attacker = source.getEntity() instanceof LivingEntity living ? living : null;
            callPack(attacker);
        }
        return hurt;
    }

    public boolean packCalled() {
        return packCalled;
    }

    @Nullable
    public UUID matriarch() {
        CompoundTag data = getPersistentData();
        return data.hasUUID(TAG_MATRIARCH) ? data.getUUID(TAG_MATRIARCH) : null;
    }

    public List<AbyssalEelEntity> callPack(@Nullable LivingEntity target) {
        List<AbyssalEelEntity> out = new ArrayList<>();
        if (!(level() instanceof ServerLevel server) || !isElite()) {
            return out;
        }
        int count = ECHoannaNativesB.Config.eel().eliteSummonCount();
        for (int i = 0; i < count; i++) {
            AbyssalEelEntity eel = ECHoannaNativesB.ABYSSAL_EEL.get().create(server);
            if (eel == null) {
                break;
            }
            Vec3 at = callSpot(eel);
            eel.moveTo(at.x, at.y, at.z, random.nextFloat() * 360F, 0F);
            eel.getPersistentData().putUUID(TAG_MATRIARCH, getUUID());
            SpawnOrigin.set(eel, Origin.SUMMONED);
            EventHooks.finalizeMobSpawn(eel, server, server.getCurrentDifficultyAt(eel.blockPosition()), MobSpawnType.MOB_SUMMONED, null);
            if (eel.isSpawnCancelled()) {
                continue;
            }
            if (target != null && target.isAlive()) {
                eel.setTarget(target);
            }
            if (server.addFreshEntity(eel)) {
                out.add(eel);
                server.sendParticles(ParticleTypes.BUBBLE, eel.getX(), eel.getY(0.5D), eel.getZ(), 10, 0.3D, 0.2D, 0.3D, 0.05D);
            }
        }
        if (!out.isEmpty()) {
            anims.play(this, ANIM_CALL);
            playSound(ECHoannaNativesB.SOUND_EEL_CALL.get(), 1F, 1F);
        }
        return out;
    }

    private Vec3 callSpot(AbyssalEelEntity eel) {
        for (int i = 0; i < 8; i++) {
            Vec3 at = position().add((random.nextDouble() - 0.5D) * 2D * CALL_RADIUS, (random.nextDouble() - 0.5D) * 2D,
                    (random.nextDouble() - 0.5D) * 2D * CALL_RADIUS);
            AABB box = eel.getType().getDimensions().makeBoundingBox(at);
            if (level().noCollision(eel, box) && level().getFluidState(BlockPos.containing(at)).is(FluidTags.WATER)) {
                return at;
            }
        }
        return position();
    }

    /** 叫来的不给经验（群首一直不死、困住它会变成经验塔） */
    @Override
    protected int getBaseExperienceReward() {
        return matriarch() != null ? 0 : super.getBaseExperienceReward();
    }

    @Override
    public void addAdditionalSaveData(CompoundTag tag) {
        super.addAdditionalSaveData(tag);
        tag.putBoolean(TAG_CALLED, packCalled);
    }

    @Override
    public void readAdditionalSaveData(CompoundTag tag) {
        super.readAdditionalSaveData(tag);
        packCalled = tag.getBoolean(TAG_CALLED);
    }

    @Override
    protected SoundEvent getAmbientSound() {
        return ECHoannaNativesB.SOUND_EEL_AMBIENT.get();
    }

    @Override
    protected SoundEvent getHurtSound(DamageSource source) {
        return ECHoannaNativesB.SOUND_EEL_HURT.get();
    }

    @Override
    protected SoundEvent getDeathSound() {
        return ECHoannaNativesB.SOUND_EEL_DEATH.get();
    }

    @Override
    public int getMaxSpawnClusterSize() {
        return 3;
    }

    private final class BiteGoal extends MeleeAttackGoal {

        BiteGoal() {
            super(AbyssalEelEntity.this, 1.2D, true);
        }

        @Override
        public boolean canUse() {
            return isInWater() && super.canUse();
        }

        @Override
        public boolean canContinueToUse() {
            return isInWater() && super.canContinueToUse();
        }
    }
}
