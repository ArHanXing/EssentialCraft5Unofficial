package com.flameforge.essentialcraft5.shim.event.entity.living;

import net.minecraft.world.effect.MobEffectInstance;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.LivingEntity;

public abstract class MobEffectEvent extends LivingEvent {
    private final MobEffectInstance effect;

    protected MobEffectEvent(LivingEntity entity, MobEffectInstance effect) {
        super(entity);
        this.effect = effect;
    }

    public MobEffectInstance getEffectInstance() {
        return effect;
    }

    public static class Applicable extends MobEffectEvent {
        public enum Result {
            APPLY, DEFAULT, DO_NOT_APPLY
        }

        private final Entity source;
        private Result result = Result.DEFAULT;

        public Applicable(LivingEntity entity, MobEffectInstance effect, Entity source) {
            super(entity, effect);
            this.source = source;
        }

        public Entity getEffectSource() {
            return source;
        }

        public Result getResult() {
            return result;
        }

        public void setResult(Result result) {
            this.result = result;
        }

        public boolean getApplicationResult() {
            return result == Result.APPLY || (result == Result.DEFAULT && getEntity().canBeAffected(getEffectInstance()));
        }
    }
}
