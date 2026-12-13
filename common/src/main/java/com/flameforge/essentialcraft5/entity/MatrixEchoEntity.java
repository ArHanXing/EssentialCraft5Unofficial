package com.flameforge.essentialcraft5.entity;

import com.flameforge.essentialcraft5.matrix.MatrixTrials;
import com.flameforge.essentialcraft5.registry.ECMatrix;
import com.flameforge.essentialcraft5.util.SpawnOrigin;
import net.minecraft.core.BlockPos;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.network.syncher.EntityDataAccessor;
import net.minecraft.network.syncher.EntityDataSerializers;
import net.minecraft.network.syncher.SynchedEntityData;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvent;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.tags.DamageTypeTags;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.effect.MobEffectCategory;
import net.minecraft.world.effect.MobEffectInstance;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.TraceableEntity;
import net.minecraft.world.entity.ai.attributes.AttributeInstance;
import net.minecraft.world.entity.ai.attributes.AttributeSupplier;
import net.minecraft.world.entity.ai.attributes.Attributes;
import net.minecraft.world.entity.ai.goal.FloatGoal;
import net.minecraft.world.entity.ai.goal.LookAtPlayerGoal;
import net.minecraft.world.entity.ai.goal.MeleeAttackGoal;
import net.minecraft.world.entity.ai.goal.RandomLookAroundGoal;
import net.minecraft.world.entity.monster.Monster;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.storage.loot.BuiltInLootTables;
import net.minecraft.world.phys.Vec3;
import org.jetbrains.annotations.Nullable;

import java.util.Optional;
import java.util.UUID;
import net.minecraft.resources.ResourceKey;
import net.minecraft.world.level.storage.loot.LootTable;

// 死了不走原版死亡流程：不让别的模组、混合端插件把它当成一次击杀（杀怪给钱之类），也不掉落、不给经验和 UBMRU
// 在 essentialcraft5:growth_excluded 里，凡是读这个标签的成长机制都不认它
public class MatrixEchoEntity extends Monster {

    public static final double MOVEMENT_SPEED = 0.3D;
    public static final double FOLLOW_RANGE = 32D;

    private static final EntityDataAccessor<Optional<UUID>> DATA_TRIALIST =
            SynchedEntityData.defineId(MatrixEchoEntity.class, EntityDataSerializers.OPTIONAL_UUID);
    private static final EntityDataAccessor<Integer> DATA_MATRIX_TYPE =
            SynchedEntityData.defineId(MatrixEchoEntity.class, EntityDataSerializers.INT);

    @Nullable
    private BlockPos crucible;
    private int stuckStrikes;

    public MatrixEchoEntity(EntityType<? extends MatrixEchoEntity> type, Level level) {
        super(type, level);
        this.xpReward = 0;
        setCanPickUpLoot(false);
    }

    public static AttributeSupplier.Builder createAttributes() {
        return Monster.createMonsterAttributes()
                .add(Attributes.MAX_HEALTH, 20D)
                .add(Attributes.MOVEMENT_SPEED, MOVEMENT_SPEED)
                .add(Attributes.ATTACK_DAMAGE, 3D)
                .add(Attributes.FOLLOW_RANGE, FOLLOW_RANGE);
    }

    @Nullable
    public static MatrixEchoEntity create(ServerLevel level, ServerPlayer trialist, int matrixType, int health, int damage, BlockPos crucible,
                                          Vec3 at) {
        MatrixEchoEntity echo = ECMatrix.MATRIX_ECHO.get().create(level);
        if (echo == null) {
            return null;
        }
        float yaw = (float) (Math.toDegrees(Math.atan2(trialist.getZ() - at.z, trialist.getX() - at.x)) - 90D);
        echo.moveTo(at.x, at.y, at.z, yaw, 0F);
        echo.setYHeadRot(yaw);
        echo.entityData.set(DATA_TRIALIST, Optional.of(trialist.getUUID()));
        echo.entityData.set(DATA_MATRIX_TYPE, Math.max(0, Math.min(4, matrixType)));
        echo.crucible = crucible.immutable();
        AttributeInstance maxHealth = echo.getAttribute(Attributes.MAX_HEALTH);
        if (maxHealth != null) {
            maxHealth.setBaseValue(Math.max(1, health));
        }
        echo.setHealth(echo.getMaxHealth());
        AttributeInstance attack = echo.getAttribute(Attributes.ATTACK_DAMAGE);
        if (attack != null) {
            attack.setBaseValue(Math.max(0, damage));
        }
        SpawnOrigin.set(echo, SpawnOrigin.Origin.SUMMONED);
        return echo;
    }

    @Override
    protected void defineSynchedData(SynchedEntityData.Builder builder) {
        super.defineSynchedData(builder);
        builder.define(DATA_TRIALIST, Optional.empty());
        builder.define(DATA_MATRIX_TYPE, 0);
    }

    @Override
    protected void registerGoals() {
        goalSelector.addGoal(0, new FloatGoal(this));
        goalSelector.addGoal(2, new MeleeAttackGoal(this, 1D, true));
        goalSelector.addGoal(8, new LookAtPlayerGoal(this, Player.class, 8F));
        goalSelector.addGoal(8, new RandomLookAroundGoal(this));
    }

    @Nullable
    public UUID trialist() {
        return entityData.get(DATA_TRIALIST).orElse(null);
    }

    public int matrixType() {
        return entityData.get(DATA_MATRIX_TYPE);
    }

    @Nullable
    public BlockPos crucible() {
        return crucible;
    }

    public boolean isTrialist(@Nullable Entity entity) {
        UUID id = trialist();
        return entity instanceof Player && id != null && id.equals(entity.getUUID());
    }

    public int stuckStrikes() {
        return stuckStrikes;
    }

    public void setStuckStrikes(int strikes) {
        stuckStrikes = Math.max(0, strikes);
    }

    @Override
    public void tick() {
        super.tick();
        if (level().isClientSide) {
            return;
        }
        ServerPlayer target = MatrixTrials.targetFor(this);
        if (target == null) {
            discard();
            return;
        }
        if (getTarget() != target) {
            setTarget(target);
        }
    }

    @Override
    public void setTarget(@Nullable net.minecraft.world.entity.LivingEntity target) {
        // 只认试炼者：别的模组的嘲讽、引怪效果想改它的目标一律不收
        if (target == null || isTrialist(target)) {
            super.setTarget(target);
        }
    }

    @Override
    public boolean isInvulnerableTo(DamageSource source) {
        if (super.isInvulnerableTo(source)) {
            return true;
        }
        if (source.is(DamageTypeTags.BYPASSES_INVULNERABILITY)) {
            return false;
        }
        return !isTrialist(source.getEntity());
    }

    @Override
    public boolean doHurtTarget(Entity target) {
        return isTrialist(target) && super.doHurtTarget(target);
    }

    // 客户端收服务端同步来的效果不拦
    @Override
    public boolean addEffect(MobEffectInstance effect, @Nullable Entity source) {
        if (!level().isClientSide && !acceptsEffect(effect, source)) {
            return false;
        }
        return super.addEffect(effect, source);
    }

    @Override
    public void forceAddEffect(MobEffectInstance effect, @Nullable Entity source) {
        if (!level().isClientSide && !acceptsEffect(effect, source)) {
            return;
        }
        super.forceAddEffect(effect, source);
    }

    // 没有来源的只收有害效果：别的模组的武器加效果时常常不带来源，不能因此让试炼者的武器失效
    public boolean acceptsEffect(MobEffectInstance effect, @Nullable Entity source) {
        Entity caster = source instanceof TraceableEntity traced ? traced.getOwner() : source;
        if (caster == null) {
            return source == null && effect.getEffect().value().getCategory() == MobEffectCategory.HARMFUL;
        }
        return isTrialist(caster);
    }

    // 瞬间治疗、别的模组的群体治疗都绕过伤害判断直接调这里；回响本来没有正当的回血来源
    @Override
    public void heal(float amount) {
    }

    // 不着火：着火的伤害没有攻击者，本来就伤不到它，烧着只是假象
    @Override
    public void setRemainingFireTicks(int ticks) {
        super.setRemainingFireTicks(0);
    }

    // 别的模组直接 setHealth 到 0 时，原版只放 20 刻倒地动画再移除，试炼收不到「打倒了一只」还占着名额，所以当刻补走一次 die
    // 伤害来源取 40 刻内最近一次受伤，没有就用 generic；dead 标记防止重复报告
    @Override
    protected void tickDeath() {
        if (!level().isClientSide && !dead && !isRemoved()) {
            DamageSource last = getLastDamageSource();
            die(last != null ? last : damageSources().generic());
            return;
        }
        super.tickDeath();
    }

    // 不调父类：父类会发 LivingDeathEvent、掉落、给经验、记击杀者的统计
    @Override
    public void die(DamageSource source) {
        if (isRemoved() || dead) {
            return;
        }
        dead = true;
        if (level() instanceof ServerLevel server) {
            MatrixTrials.onEchoDeath(this, source);
            server.sendParticles(ParticleTypes.REVERSE_PORTAL, getX(), getY() + 1D, getZ(), 24, 0.3D, 0.6D, 0.3D, 0.05D);
            server.playSound(null, getX(), getY(), getZ(), SoundEvents.AMETHYST_CLUSTER_BREAK, SoundSource.HOSTILE, 1F, 0.8F);
        }
        discard();
    }

    @Override
    protected ResourceKey<LootTable> getDefaultLootTable() {
        return BuiltInLootTables.EMPTY;
    }

    @Override
    protected void dropCustomDeathLoot(ServerLevel level, DamageSource source, boolean recentlyHit) {
    }

    @Override
    public boolean shouldDropExperience() {
        return false;
    }

    @Override
    public boolean canPickUpLoot() {
        return false;
    }

    @Override
    public boolean canTrample(BlockState state, BlockPos pos, float fallDistance) {
        return false;
    }

    @Override
    public boolean canChangeDimensions(Level from, Level to) {
        return false;
    }

    @Override
    public boolean isPersistenceRequired() {
        return true;
    }

    // 试炼自己处理（收回回响、改成引导），免得试炼还以为它在场
    @Override
    protected boolean shouldDespawnInPeaceful() {
        return false;
    }

    @Override
    public boolean removeWhenFarAway(double distanceSquared) {
        return false;
    }

    @Override
    protected @Nullable SoundEvent getAmbientSound() {
        return null;
    }

    @Override
    protected SoundEvent getHurtSound(DamageSource source) {
        return SoundEvents.AMETHYST_BLOCK_HIT;
    }

    @Override
    protected @Nullable SoundEvent getDeathSound() {
        return null;
    }
}
