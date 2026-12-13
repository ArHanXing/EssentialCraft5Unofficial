package com.flameforge.essentialcraft5.event.damage;

import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.entity.LivingEntity;
import net.neoforged.bus.api.ICancellableEvent;
import net.neoforged.neoforge.common.damagesource.DamageContainer;
import net.neoforged.neoforge.event.entity.living.LivingEvent;

/**
 * actuallyHurt 开头发的受伤阶段：举盾、受击无敌扣差值之后，护甲之前。取消或改成不大于 0 时这一下到此为止，
 * 不再发 {@code LivingDamageEvent}、不掉血。由 {@link ECDamageHooks#fireHurt} 发出。
 */
public class ECLivingHurtEvent extends LivingEvent implements ICancellableEvent {
    private final DamageSource source;
    private final DamageContainer container;
    private float amount;

    public ECLivingHurtEvent(LivingEntity entity, DamageSource source, DamageContainer container, float amount) {
        super(entity);
        this.source = source;
        this.container = container;
        this.amount = amount;
    }

    public DamageSource getSource() {
        return source;
    }

    public DamageContainer getContainer() {
        return container;
    }

    public float getAmount() {
        return amount;
    }

    public void setAmount(float amount) {
        this.amount = amount;
    }
}
