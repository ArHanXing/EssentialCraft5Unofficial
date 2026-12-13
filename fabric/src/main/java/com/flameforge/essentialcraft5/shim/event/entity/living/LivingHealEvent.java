package com.flameforge.essentialcraft5.shim.event.entity.living;

import com.flameforge.essentialcraft5.shim.eventbus.api.Cancelable;
import net.minecraft.world.entity.LivingEntity;

@Cancelable
public class LivingHealEvent extends LivingEvent {
    private float amount;

    public LivingHealEvent(LivingEntity entity, float amount) {
        super(entity);
        this.amount = amount;
    }

    public float getAmount() {
        return amount;
    }

    public void setAmount(float amount) {
        this.amount = amount;
    }
}
