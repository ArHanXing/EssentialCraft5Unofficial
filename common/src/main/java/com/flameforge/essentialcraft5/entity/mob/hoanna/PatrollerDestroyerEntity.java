package com.flameforge.essentialcraft5.entity.mob.hoanna;

import com.flameforge.essentialcraft5.entity.ArmorDestroyerEntity;
import com.flameforge.essentialcraft5.entity.mob.WildMobBolt;
import com.flameforge.essentialcraft5.registry.ECHoannaNativesC;
import com.flameforge.essentialcraft5.registry.ECMaterials;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.entity.projectile.ItemSupplier;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.Level;
import net.minecraft.world.phys.Vec3;
import org.jetbrains.annotations.Nullable;

// 全息投影那一发（ArmorDestroyerEntity）只认放出它的全息投影和它的参战名单，巡卫用不了，这里另做一个外观、效果一样的
public class PatrollerDestroyerEntity extends WildMobBolt implements ItemSupplier {

    // 同全息投影那一发
    public static final int LIFETIME = ArmorDestroyerEntity.LIFETIME;

    public PatrollerDestroyerEntity(EntityType<? extends PatrollerDestroyerEntity> type, Level level) {
        super(type, level);
    }

    public PatrollerDestroyerEntity(Level level, LivingEntity shooter) {
        super(ECHoannaNativesC.PATROLLER_DESTROYER.get(), level, shooter);
    }

    @Nullable
    public static PatrollerDestroyerEntity shoot(ServerLevel level, LivingEntity shooter, LivingEntity target, float speed, float inaccuracy) {
        PatrollerDestroyerEntity bolt = new PatrollerDestroyerEntity(level, shooter);
        Vec3 aim = target.getEyePosition().subtract(bolt.position());
        bolt.shoot(aim.x, aim.y, aim.z, speed, inaccuracy);
        return level.addFreshEntity(bolt) && !bolt.isRemoved() ? bolt : null;
    }

    @Override
    protected int lifetime() {
        return LIFETIME;
    }

    @Override
    public void tick() {
        super.tick();
        if (!level().isClientSide && !isRemoved()) {
            Entity owner = getOwner();
            if (!(owner instanceof LivingEntity living) || living.isRemoved() || living.isDeadOrDying()) {
                discard();
            }
        }
    }

    @Override
    protected void hitLiving(LivingEntity target, @Nullable Entity owner) {
        applyHit(target);
    }

    public void applyHit(LivingEntity target) {
        if (target instanceof Player player) {
            ArmorDestroyerEntity.wear(player);
        }
        level().playSound(null, getX(), getY(), getZ(), SoundEvents.ITEM_BREAK, SoundSource.HOSTILE, 0.3F, 2F);
    }

    public boolean hits(Entity target) {
        return canHitEntity(target);
    }

    @Override
    protected void trail() {
        if (random.nextInt(2) == 0) {
            level().addParticle(ParticleTypes.END_ROD, getX(), getY() + getBbHeight() * 0.5D, getZ(), 0D, 0D, 0D);
        }
    }

    @Override
    public ItemStack getItem() {
        return new ItemStack(ECMaterials.MAGICAL_SLAG.get());
    }
}
