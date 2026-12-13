package com.flameforge.essentialcraft5.shim.event.entity.living;

import net.minecraft.world.entity.LivingEntity;

public abstract class LivingConversionEvent extends LivingEvent {
    public LivingConversionEvent(LivingEntity entity) {
        super(entity);
    }

    public static class Post extends LivingConversionEvent {
        private final LivingEntity outcome;

        public Post(LivingEntity entity, LivingEntity outcome) {
            super(entity);
            this.outcome = outcome;
        }

        public LivingEntity getOutcome() {
            return outcome;
        }
    }
}
