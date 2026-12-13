package com.flameforge.essentialcraft5.entity.mob.hoanna;

import com.flameforge.essentialcraft5.entity.mob.WildMobBolt;
import com.flameforge.essentialcraft5.registry.ECDamageTypes;
import com.flameforge.essentialcraft5.registry.ECHoannaNativesC;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.level.Level;
import net.minecraft.world.phys.Vec3;
import org.jetbrains.annotations.Nullable;

// 转向有上限，绕着跑、拐弯能甩开
public class RevenantBladeEntity extends WildMobBolt {

    public static final int COAST_TICKS = 40;
    public static final float SPEED = 0.55F;
    public static final double TURN = 0.18D;
    public static final float FALLBACK_DAMAGE = 5F;

    private float damage = FALLBACK_DAMAGE;
    private int homingTicks = 60;
    @Nullable
    private LivingEntity target;

    public RevenantBladeEntity(EntityType<? extends RevenantBladeEntity> type, Level level) {
        super(type, level);
    }

    private RevenantBladeEntity(Level level, LivingEntity shooter) {
        super(ECHoannaNativesC.REVENANT_BLADE.get(), level, shooter);
    }

    @Nullable
    public static RevenantBladeEntity launch(ServerLevel level, LivingEntity shooter, LivingEntity target, Vec3 at, float damage, int homingTicks) {
        RevenantBladeEntity blade = new RevenantBladeEntity(level, shooter);
        blade.moveTo(at.x, at.y, at.z, shooter.getYRot(), 0F);
        blade.damage = Float.isFinite(damage) ? Math.max(0F, damage) : FALLBACK_DAMAGE;
        blade.homingTicks = Math.max(1, homingTicks);
        blade.target = target;
        blade.setDeltaMovement(new Vec3(0D, 0.25D, 0D));
        return level.addFreshEntity(blade) && !blade.isRemoved() ? blade : null;
    }

    @Override
    protected int lifetime() {
        return homingTicks + COAST_TICKS;
    }

    public float damage() {
        return damage;
    }

    public int homingTicks() {
        return homingTicks;
    }

    @Nullable
    public LivingEntity target() {
        return target;
    }

    @Override
    public void tick() {
        if (!level().isClientSide) {
            steer();
        }
        super.tick();
    }

    private void steer() {
        LivingEntity aim = target;
        if (aim == null || tickCount > homingTicks || !aim.isAlive() || aim.isRemoved() || aim.level() != level()) {
            return;
        }
        if (getOwner() instanceof CatacombRevenantEntity owner && !owner.isSkillTarget(aim)) {
            target = null;
            return;
        }
        Vec3 want = aim.position().add(0D, aim.getBbHeight() * 0.5D, 0D).subtract(position());
        if (want.lengthSqr() < 1.0E-6D) {
            return;
        }
        Vec3 current = getDeltaMovement();
        Vec3 dir = current.lengthSqr() < 1.0E-6D ? want.normalize() : current.normalize().lerp(want.normalize(), TURN).normalize();
        setDeltaMovement(dir.scale(SPEED));
    }

    @Override
    protected void hitLiving(LivingEntity victim, @Nullable Entity owner) {
        victim.hurt(ECDamageTypes.mobBolt(this, owner), damage);
    }

    @Override
    protected void trail() {
        level().addParticle(ParticleTypes.SOUL_FIRE_FLAME, getX(), getY() + getBbHeight() * 0.5D, getZ(), 0D, 0D, 0D);
    }

    @Override
    protected void burst() {
        for (int i = 0; i < 6; i++) {
            level().addParticle(ParticleTypes.SOUL, getX(), getY() + getBbHeight() * 0.5D, getZ(),
                    (random.nextDouble() - 0.5D) * 0.1D, random.nextDouble() * 0.08D, (random.nextDouble() - 0.5D) * 0.1D);
        }
    }

    @Override
    public boolean isPickable() {
        return true;
    }

    @Override
    public float getPickRadius() {
        return 0.5F;
    }

    @Override
    public boolean hurt(DamageSource source, float amount) {
        if (isInvulnerableTo(source) || source.getEntity() == null || source.getEntity() == getOwner()) {
            return false;
        }
        if (!level().isClientSide && !isRemoved()) {
            playSound(ECHoannaNativesC.SOUND_BLADE_BREAK.get(), 0.8F, 1F);
            level().broadcastEntityEvent(this, (byte) 3);
            discard();
        }
        return true;
    }
}
