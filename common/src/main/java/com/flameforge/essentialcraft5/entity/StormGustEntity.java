package com.flameforge.essentialcraft5.entity;

import com.flameforge.essentialcraft5.entity.mob.WildMobBolt;
import com.flameforge.essentialcraft5.registry.ECDamageTypes;
import com.flameforge.essentialcraft5.registry.ECWildMobs;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.ai.attributes.Attributes;
import net.minecraft.world.level.Level;
import net.minecraft.world.phys.Vec3;
import org.jetbrains.annotations.Nullable;

public class StormGustEntity extends WildMobBolt {

    public static final int LIFETIME = 50;
    public static final float SPEED = 1.3F;

    public StormGustEntity(EntityType<? extends StormGustEntity> type, Level level) {
        super(type, level);
    }

    public StormGustEntity(Level level, LivingEntity shooter) {
        super(ECWildMobs.STORM_GUST.get(), level, shooter);
    }

    @Override
    protected int lifetime() {
        return LIFETIME;
    }

    @Override
    protected void hitLiving(LivingEntity target, @Nullable Entity owner) {
        float damage = (float) ECWildMobs.Config.stormGustDamage();
        boolean landed = damage <= 0F || target.hurt(ECDamageTypes.mobBolt(this, owner), damage);
        if (landed) {
            push(target, getDeltaMovement());
        }
    }

    public static void push(LivingEntity target, Vec3 motion) {
        double strength = ECWildMobs.Config.stormGustKnockback() * (1D - target.getAttributeValue(Attributes.KNOCKBACK_RESISTANCE));
        Vec3 flat = new Vec3(motion.x, 0D, motion.z);
        if (strength <= 0D || flat.lengthSqr() < 1.0E-6D) {
            return;
        }
        Vec3 dir = flat.normalize().scale(strength);
        target.push(dir.x, 0.25D * Math.min(1D, strength), dir.z);
        target.hurtMarked = true;
    }

    @Override
    protected void trail() {
    }

    @Override
    protected void burst() {
    }
}
