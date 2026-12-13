package com.flameforge.essentialcraft5.shim.event.entity.living;

import com.flameforge.essentialcraft5.shim.event.entity.EntityEvent;
import com.flameforge.essentialcraft5.shim.eventbus.api.Cancelable;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.LivingEntity;

public class LivingEvent extends EntityEvent {
    public LivingEvent(LivingEntity entity) {
        super(entity);
    }

    @Override
    public LivingEntity getEntity() {
        return (LivingEntity) super.getEntity();
    }

    @Cancelable
    public static class LivingTickEvent extends LivingEvent {
        public LivingTickEvent(LivingEntity entity) {
            super(entity);
        }
    }

    public static class LivingJumpEvent extends LivingEvent {
        public LivingJumpEvent(LivingEntity entity) {
            super(entity);
        }
    }

    public static class LivingVisibilityEvent extends LivingEvent {
        private final Entity lookingEntity;
        private double visibility;

        public LivingVisibilityEvent(LivingEntity entity, Entity lookingEntity, double originalMultiplier) {
            super(entity);
            this.lookingEntity = lookingEntity;
            visibility = originalMultiplier;
        }

        public Entity getLookingEntity() {
            return lookingEntity;
        }

        public void modifyVisibility(double factor) {
            visibility *= factor;
        }

        public double getVisibilityModifier() {
            return visibility;
        }
    }
}
