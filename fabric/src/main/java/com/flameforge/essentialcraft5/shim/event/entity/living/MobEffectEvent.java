package com.flameforge.essentialcraft5.shim.event.entity.living;

import com.flameforge.essentialcraft5.shim.eventbus.api.Event;
import net.minecraft.world.effect.MobEffectInstance;
import net.minecraft.world.entity.LivingEntity;

public class MobEffectEvent extends LivingEvent {
    private final MobEffectInstance effect;

    public MobEffectEvent(LivingEntity entity, MobEffectInstance effect) {
        super(entity);
        this.effect = effect;
    }

    public MobEffectInstance getEffectInstance() {
        return effect;
    }

    @Event.HasResult
    public static class Applicable extends MobEffectEvent {
        public Applicable(LivingEntity entity, MobEffectInstance effect) {
            super(entity, effect);
        }
    }
}
