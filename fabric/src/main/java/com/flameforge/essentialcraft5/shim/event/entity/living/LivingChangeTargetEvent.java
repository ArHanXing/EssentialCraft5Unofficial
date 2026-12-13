package com.flameforge.essentialcraft5.shim.event.entity.living;

import com.flameforge.essentialcraft5.shim.eventbus.api.Cancelable;
import net.minecraft.world.entity.LivingEntity;

@Cancelable
public class LivingChangeTargetEvent extends LivingEvent {
    public interface ILivingTargetType {
    }

    public enum LivingTargetType implements ILivingTargetType {
        MOB_TARGET, BEHAVIOR_TARGET
    }

    private final LivingEntity originalTarget;
    private final ILivingTargetType type;
    private LivingEntity newTarget;

    public LivingChangeTargetEvent(LivingEntity entity, LivingEntity target, ILivingTargetType type) {
        super(entity);
        this.originalTarget = target;
        this.newTarget = target;
        this.type = type;
    }

    public ILivingTargetType getTargetType() {
        return type;
    }

    public LivingEntity getOriginalTarget() {
        return originalTarget;
    }

    public LivingEntity getNewTarget() {
        return newTarget;
    }

    public void setNewTarget(LivingEntity target) {
        newTarget = target;
    }
}
