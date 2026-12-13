package com.flameforge.essentialcraft5.shim.event.entity.living;

import com.flameforge.essentialcraft5.shim.common.damagesource.DamageContainer;
import com.flameforge.essentialcraft5.shim.common.damagesource.DamageContainer.Reduction;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.entity.LivingEntity;

public abstract class LivingDamageEvent extends LivingEvent {
    private LivingDamageEvent(LivingEntity entity) {
        super(entity);
    }

    public static class Pre extends LivingDamageEvent {
        private final DamageContainer container;

        public Pre(LivingEntity entity, DamageContainer container) {
            super(entity);
            this.container = container;
        }

        public DamageContainer getContainer() {
            return container;
        }

        public DamageSource getSource() {
            return container.getSource();
        }

        public float getOriginalDamage() {
            return container.getOriginalDamage();
        }

        public float getNewDamage() {
            return container.getNewDamage();
        }

        public void setNewDamage(float amount) {
            container.setNewDamage(amount);
        }
    }

    public static class Post extends LivingDamageEvent {
        private static final Reduction[] TYPES = Reduction.values();

        private final DamageSource source;
        private final float original;
        private final float damage;
        private final float blocked;
        private final float shieldDamage;
        private final float[] reductions = new float[TYPES.length];

        public Post(LivingEntity entity, DamageContainer container) {
            super(entity);
            source = container.getSource();
            original = container.getOriginalDamage();
            damage = container.getNewDamage();
            blocked = container.getBlockedDamage();
            shieldDamage = container.getShieldDamage();
            for (Reduction type : TYPES) {
                reductions[type.ordinal()] = container.getReduction(type);
            }
        }

        public DamageSource getSource() {
            return source;
        }

        public float getOriginalDamage() {
            return original;
        }

        public float getNewDamage() {
            return damage;
        }

        public float getBlockedDamage() {
            return blocked;
        }

        public float getShieldDamage() {
            return shieldDamage;
        }

        public float getReduction(Reduction type) {
            return reductions[type.ordinal()];
        }
    }
}
