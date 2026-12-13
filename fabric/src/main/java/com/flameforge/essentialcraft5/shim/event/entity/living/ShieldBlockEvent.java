package com.flameforge.essentialcraft5.shim.event.entity.living;

import com.flameforge.essentialcraft5.shim.eventbus.api.Cancelable;
import net.minecraft.util.Mth;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.entity.LivingEntity;

@Cancelable
public class ShieldBlockEvent extends LivingEvent {
    private final DamageSource source;
    private final float original;
    private float blocked;
    private boolean damageShield = true;

    public ShieldBlockEvent(LivingEntity entity, DamageSource source, float blocked) {
        super(entity);
        this.source = source;
        this.original = blocked;
        this.blocked = blocked;
    }

    public DamageSource getDamageSource() {
        return source;
    }

    public float getOriginalBlockedDamage() {
        return original;
    }

    public float getBlockedDamage() {
        return blocked;
    }

    public void setBlockedDamage(float amount) {
        blocked = Mth.clamp(amount, 0F, original);
    }

    public boolean shieldTakesDamage() {
        return damageShield;
    }

    public void setShieldTakesDamage(boolean damage) {
        damageShield = damage;
    }
}
