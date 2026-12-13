package com.flameforge.essentialcraft5.entity.boss;

import com.flameforge.essentialcraft5.registry.ECBossFramework;
import com.flameforge.essentialcraft5.registry.ECCalamityHeart;
import com.flameforge.essentialcraft5.registry.ECDamageTypes;
import com.flameforge.essentialcraft5.util.ECDamageKinds;
import com.flameforge.essentialcraft5.util.ECProtection;
import net.minecraft.core.particles.DustParticleOptions;
import net.minecraft.network.syncher.EntityDataAccessor;
import net.minecraft.network.syncher.EntityDataSerializers;
import net.minecraft.network.syncher.SynchedEntityData;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.tags.DamageTypeTags;
import net.minecraft.util.Mth;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.damagesource.DamageTypes;
import net.minecraft.world.effect.MobEffectInstance;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.Mob;
import net.minecraft.world.entity.ai.attributes.AttributeInstance;
import net.minecraft.world.entity.ai.attributes.AttributeSupplier;
import net.minecraft.world.entity.ai.attributes.Attributes;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.level.Level;
import net.minecraftforge.fluids.FluidType;
import org.jetbrains.annotations.Nullable;
import org.joml.Vector3f;

// 不存盘：剩的血记在天灾之心身上，读档、区块重载后由它重新立起来；找不到天灾之心一段时间就自己消失
// 挨打口径同 Boss 档；打实的伤害记进天灾之心的伤害账，打柱子的人也算出了力
public class CalamityPillarEntity extends Mob implements BossHealthGuard.Guarded {

    public static final double HEALTH = 240D;
    public static final double MAIN_HEALTH = 360D;
    public static final int RISE_TICKS = 16;
    private static final int NO_RISE = Integer.MIN_VALUE;
    private static final int MAX_RISE_DELAY = 1200;
    public static final int ORPHAN_TICKS = 40;

    private static final EntityDataAccessor<Byte> DATA_ASPECT = SynchedEntityData.defineId(CalamityPillarEntity.class, EntityDataSerializers.BYTE);
    private static final EntityDataAccessor<Boolean> DATA_MAIN = SynchedEntityData.defineId(CalamityPillarEntity.class, EntityDataSerializers.BOOLEAN);
    private static final EntityDataAccessor<Integer> DATA_RISE = SynchedEntityData.defineId(CalamityPillarEntity.class, EntityDataSerializers.INT);

    @Nullable
    private CalamityHeartEntity heart;
    private int index = -1;
    private int orphan;
    // 构造期间还是 null；灾柱不用每秒桶，桶只是结算要的空壳
    private final BossHealthGuard healthGuard = new BossHealthGuard();
    private final BossDamageBudget guardBudget = new BossDamageBudget();

    public CalamityPillarEntity(EntityType<? extends CalamityPillarEntity> type, Level level) {
        super(type, level);
        this.xpReward = 0;
        setNoAi(true);
        setNoGravity(true);
    }

    public static AttributeSupplier.Builder createAttributes() {
        return Mob.createMobAttributes()
                .add(Attributes.MAX_HEALTH, HEALTH)
                .add(Attributes.MOVEMENT_SPEED, 0.0D)
                .add(Attributes.KNOCKBACK_RESISTANCE, 1.0D);
    }

    @Override
    protected void defineSynchedData() {
        super.defineSynchedData();
        entityData.define(DATA_ASPECT, (byte) 0);
        entityData.define(DATA_MAIN, false);
        entityData.define(DATA_RISE, NO_RISE);
    }

    public void bind(CalamityHeartEntity owner, int slot, CalamityHeartEntity.Aspect aspect, boolean main, double maxHealth, float health) {
        heart = owner;
        index = slot;
        entityData.set(DATA_ASPECT, (byte) aspect.ordinal());
        entityData.set(DATA_MAIN, main);
        AttributeInstance max = getAttribute(Attributes.MAX_HEALTH);
        if (max != null) {
            max.setBaseValue(Math.max(1D, maxHealth));
        }
        float value = Math.max(0.01F, Math.min(getMaxHealth(), health));
        if (healthGuard == null || level().isClientSide) {
            setHealth(value);
        } else {
            healthGuard.unguarded(this, value);
        }
    }

    public CalamityHeartEntity.Aspect aspect() {
        return CalamityHeartEntity.Aspect.byId(entityData.get(DATA_ASPECT));
    }

    public void markRising(long gameTime) {
        int low = (int) gameTime;
        entityData.set(DATA_RISE, low == NO_RISE ? NO_RISE + 1 : low);
    }

    public float riseProgress(float partialTick) {
        int rise = entityData.get(DATA_RISE);
        if (rise == NO_RISE) {
            return 1F;
        }
        // 只比低 32 位，差值按 int 回绕照样对；差得离谱的是时间被改过，不画动画
        int elapsed = (int) level().getGameTime() - rise;
        if (elapsed < 0) {
            return elapsed > -MAX_RISE_DELAY ? 0F : 1F;
        }
        return Mth.clamp((elapsed + partialTick) / RISE_TICKS, 0F, 1F);
    }

    public boolean main() {
        return entityData.get(DATA_MAIN);
    }

    @Nullable
    public CalamityHeartEntity heart() {
        return heart;
    }

    public int index() {
        return index;
    }

    @Override
    public void tick() {
        if (healthGuard != null && !level().isClientSide) {
            healthGuard.observe(this, this);
        }
        super.tick();
        if (!(level() instanceof ServerLevel server)) {
            return;
        }
        if (heart == null || heart.isRemoved() || !heart.isAlive() || heart.dissipating()) {
            if (++orphan >= ORPHAN_TICKS) {
                discard();
            }
            return;
        }
        orphan = 0;
        if (tickCount % 5 == 0) {
            float[] rgb = CalamityHeartEntity.rgb(aspect().color());
            server.sendParticles(new DustParticleOptions(new Vector3f(rgb[0], rgb[1], rgb[2]), main() ? 1.6F : 1.1F),
                    getX(), getY() + getBbHeight() * 0.8D, getZ(), 2, 0.3D, 0.6D, 0.3D, 0D);
        }
    }

    public boolean accepts(DamageSource source) {
        if (BossRules.unblockable(this, source)) {
            return true;
        }
        if (heart != null && heart.introActive()) {
            return false;
        }
        if (source.is(ECDamageTypes.ORBITAL_STRIKE) || source.is(DamageTypeTags.IS_FALL) || source.is(DamageTypeTags.IS_DROWNING)
                || source.is(DamageTypes.IN_WALL) || source.is(DamageTypes.CRAMMING)) {
            return false;
        }
        Entity attacker = source.getEntity();
        if (!(attacker instanceof ServerPlayer player) || !ECProtection.isRealPlayer(player) || player.isSpectator()) {
            return false;
        }
        if (player.isCreative()) {
            return true;
        }
        CalamityHeartEntity owner = heart;
        return owner != null && player.level() == level() && player.distanceTo(owner) <= owner.rosterSettings().engageRange();
    }

    @Override
    public boolean isInvulnerableTo(DamageSource source) {
        if (!level().isClientSide && !accepts(source)) {
            return true;
        }
        return super.isInvulnerableTo(source);
    }

    @Override
    public BossHealthGuard healthGuard() {
        return healthGuard;
    }

    @Override
    public BossDamageBudget guardBudget() {
        return guardBudget;
    }

    @Override
    public BossDamageBudget.Limits guardLimits() {
        return BossDamageBudget.Limits.of(ECCalamityHeart.Config.values().fight().pillarPerHit(), 0D)
                .scaled(healthGuard == null ? 1F : healthGuard.limitScale(this));
    }

    @Override
    public float guardFloor() {
        return heart != null && heart.introActive() ? Float.POSITIVE_INFINITY : 0F;
    }

    @Override
    public void setHealth(float health) {
        if (healthGuard == null || level().isClientSide) {
            super.setHealth(health);
            return;
        }
        healthGuard.set(this, this, health);
    }

    @Override
    public void onSyncedDataUpdated(EntityDataAccessor<?> key) {
        super.onSyncedDataUpdated(key);
        if (healthGuard != null && BossHealthGuard.isHealth(key) && !level().isClientSide) {
            healthGuard.observe(this, this);
        }
    }

    @Override
    public boolean hurt(DamageSource source, float amount) {
        if (level().isClientSide || !BossRules.unblockable(this, source)) {
            if (!ECDamageKinds.isMelee(source)) {
                amount *= (float) ECBossFramework.Config.values().nonMeleeMultiplier();
            }
            float cap = guardLimits().perHit();
            if (cap > 0F) {
                amount = Math.min(amount, cap);
            }
        }
        float before = getHealth();
        boolean hurt = super.hurt(source, amount);
        CalamityHeartEntity owner = heart;
        if (hurt && owner != null && !level().isClientSide) {
            float dealt = Math.max(0F, before - Math.max(0F, getHealth()));
            if (dealt > 0F) {
                owner.bossRoster().noteDamage(source, dealt);
            }
            float half = getMaxHealth() * 0.5F;
            if (before > half && getHealth() <= half && getHealth() > 0F) {
                owner.onPillarHalf(this, index);
            }
        }
        return hurt;
    }

    @Override
    public void die(DamageSource source) {
        if (healthGuard != null && !level().isClientSide) {
            // 先对一遍生命，生命没真扣到 0 就调 die()：不算倒下
            healthGuard.observe(this, this);
            if (healthGuard.refusesDeath(this)) {
                return;
            }
        }
        boolean wasDead = dead;
        super.die(source);
        CalamityHeartEntity owner = heart;
        if (!wasDead && dead && owner != null && !level().isClientSide) {
            owner.onPillarFell(this, index);
        }
    }

    @Override
    public void knockback(double strength, double x, double z) {
    }

    @Override
    public boolean canBeAffected(MobEffectInstance effect) {
        return false;
    }

    @Override
    public boolean causeFallDamage(float distance, float multiplier, DamageSource source) {
        return false;
    }

    @Override
    public boolean canDrownInFluidType(FluidType type) {
        return false;
    }

    @Override
    public boolean isPushedByFluid() {
        return false;
    }

    @Override
    protected void pushEntities() {
    }

    @Override
    public boolean startRiding(Entity vehicle, boolean force) {
        return false;
    }

    @Override
    public boolean canBeLeashed(Player player) {
        return false;
    }

    @Override
    public boolean canChangeDimensions() {
        return false;
    }

    @Override
    protected boolean shouldDropLoot() {
        return false;
    }

    @Override
    public boolean shouldDropExperience() {
        return false;
    }

    @Override
    public boolean shouldBeSaved() {
        return false;
    }

    @Override
    public boolean removeWhenFarAway(double distance) {
        return false;
    }

    @Override
    public boolean isPushable() {
        return false;
    }
}
