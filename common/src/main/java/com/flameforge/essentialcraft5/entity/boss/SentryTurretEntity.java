package com.flameforge.essentialcraft5.entity.boss;

import com.flameforge.essentialcraft5.network.S2CBossWarningPacket;
import com.flameforge.essentialcraft5.registry.ECDamageTypes;
import com.flameforge.essentialcraft5.registry.ECHoannaNativesA;
import com.flameforge.essentialcraft5.registry.ECTownSentry;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.sounds.SoundEvent;
import net.minecraft.sounds.SoundSource;
import net.minecraft.util.Mth;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.ai.attributes.AttributeSupplier;
import net.minecraft.world.entity.ai.attributes.Attributes;
import net.minecraft.world.entity.monster.Monster;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.level.Level;
import net.minecraft.world.phys.Vec3;
import org.jetbrains.annotations.Nullable;

// 不存盘：守望者读档后有人进名单时重新架，不会读回来没主人的炮台；找不到主人的下一刻自己消失
// 在 growth_excluded 里：不给同调点、不算公平来源
public class SentryTurretEntity extends Monster {

    public static final int TRACER_COLOR = 0xFF8A3A;

    public static final int RETARGET_TICKS = 10;

    @Nullable
    private TownSentryEntity owner;
    private int cooldown;

    public SentryTurretEntity(EntityType<? extends SentryTurretEntity> type, Level level) {
        super(type, level);
        this.xpReward = 0;
    }

    public static AttributeSupplier.Builder createAttributes() {
        return Monster.createMonsterAttributes()
                .add(Attributes.MAX_HEALTH, ECTownSentry.Config.DEFAULTS.turrets().health())
                .add(Attributes.ARMOR, 0.0D)
                .add(Attributes.MOVEMENT_SPEED, 0.0D)
                .add(Attributes.KNOCKBACK_RESISTANCE, 1.0D)
                .add(Attributes.FOLLOW_RANGE, 24.0D);
    }

    public void bind(TownSentryEntity sentry) {
        this.owner = sentry;
        ECTownSentry.Config.Turrets cfg = ECTownSentry.Config.values().turrets();
        var health = getAttribute(Attributes.MAX_HEALTH);
        if (health != null) {
            health.setBaseValue(cfg.health());
        }
        setHealth(getMaxHealth());
        cooldown = Math.max(1, cfg.intervalTicks() / 2);
    }

    @Nullable
    public TownSentryEntity owner() {
        return owner;
    }

    public int cooldown() {
        return cooldown;
    }

    @Override
    protected void registerGoals() {
    }

    @Override
    protected void customServerAiStep() {
        super.customServerAiStep();
        tickTurret();
    }

    public void tickTurret() {
        if (!(level() instanceof ServerLevel)) {
            return;
        }
        TownSentryEntity sentry = owner;
        if (sentry == null || !sentry.isAlive() || sentry.isRemoved() || sentry.level() != level()) {
            discard();
            return;
        }
        if (--cooldown > 0) {
            return;
        }
        LivingEntity target = sentry.turretTarget(this);
        if (target == null) {
            cooldown = RETARGET_TICKS;
            return;
        }
        fire(target);
        cooldown = ECTownSentry.Config.values().turrets().intervalTicks();
    }

    public boolean fire(LivingEntity target) {
        Vec3 from = getEyePosition();
        Vec3 to = target.position().add(0D, target.getBbHeight() * 0.5D, 0D);
        float yaw = (float) (Mth.atan2(to.z - from.z, to.x - from.x) * Mth.RAD_TO_DEG) - 90F;
        setYRot(yaw);
        setYHeadRot(yaw);
        setYBodyRot(yaw);
        if (level() instanceof ServerLevel server) {
            server.playSound(null, getX(), getY(), getZ(), ECTownSentry.SOUND_TURRET_FIRE.get(), SoundSource.HOSTILE, 1F, 1.4F);
            server.playSound(null, getX(), getY(), getZ(), ECHoannaNativesA.SOUND_SCAVENGER_SHOOT.get(), SoundSource.HOSTILE, 0.8F, 1.1F);
            BossWarnings.resolve(this, S2CBossWarningPacket.FX_TRACER, from, 0D, 0D, to.subtract(from), 0, TRACER_COLOR, 0);
        }
        float damage = (float) ECTownSentry.Config.values().turrets().damage();
        return damage > 0F && target.hurt(ECDamageTypes.mobBolt(this), damage);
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
    protected boolean shouldDropLoot() {
        return false;
    }

    @Override
    public boolean shouldDropExperience() {
        return false;
    }

    @Override
    public boolean isPushable() {
        return false;
    }

    @Override
    public boolean isPushedByFluid() {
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
    public boolean canPickUpLoot() {
        return false;
    }

    @Override
    protected boolean canRide(Entity vehicle) {
        return false;
    }

    @Override
    protected SoundEvent getHurtSound(DamageSource source) {
        return ECTownSentry.SOUND_TURRET_HURT.get();
    }

    @Override
    protected SoundEvent getDeathSound() {
        return ECTownSentry.SOUND_TURRET_DEATH.get();
    }
}
