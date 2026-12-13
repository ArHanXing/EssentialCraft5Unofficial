package com.flameforge.essentialcraft5.shim.event.entity.living;

import com.flameforge.essentialcraft5.shim.bus.api.ICancellableEvent;
import com.flameforge.essentialcraft5.shim.common.damagesource.DamageContainer;
import net.minecraft.util.Mth;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.entity.LivingEntity;

public class LivingShieldBlockEvent extends LivingEvent implements ICancellableEvent {
    private final DamageContainer container;
    private final boolean originalBlock;
    private boolean blocked;
    private float blockedDamage;
    private float shieldDamage;

    public LivingShieldBlockEvent(LivingEntity entity, DamageContainer container, boolean blocked) {
        super(entity);
        this.container = container;
        this.originalBlock = blocked;
        this.blocked = blocked;
        blockedDamage = container.getNewDamage();
        shieldDamage = blockedDamage;
    }

    public DamageContainer getDamageContainer() {
        return container;
    }

    public DamageSource getDamageSource() {
        return container.getSource();
    }

    public boolean getOriginalBlock() {
        return originalBlock;
    }

    public boolean getBlocked() {
        return blocked;
    }

    public void setBlocked(boolean blocked) {
        this.blocked = blocked;
    }

    public float getOriginalBlockedDamage() {
        return container.getNewDamage();
    }

    public float getBlockedDamage() {
        return Math.min(blockedDamage, getOriginalBlockedDamage());
    }

    public void setBlockedDamage(float amount) {
        blockedDamage = Mth.clamp(amount, 0F, getOriginalBlockedDamage());
    }

    public float shieldDamage() {
        if (!blocked) {
            return 0F;
        }
        return shieldDamage >= 0F ? shieldDamage : getBlockedDamage();
    }

    public void setShieldDamage(float amount) {
        shieldDamage = amount;
    }
}
