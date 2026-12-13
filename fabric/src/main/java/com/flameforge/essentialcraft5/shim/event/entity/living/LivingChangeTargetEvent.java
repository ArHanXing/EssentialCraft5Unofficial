package com.flameforge.essentialcraft5.shim.event.entity.living;

import com.flameforge.essentialcraft5.shim.bus.api.ICancellableEvent;
import net.minecraft.world.entity.LivingEntity;

public class LivingChangeTargetEvent extends LivingEvent implements ICancellableEvent {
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

    public LivingEntity getOriginalAboutToBeSetTarget() {
        return originalTarget;
    }

    public LivingEntity getNewAboutToBeSetTarget() {
        return newTarget;
    }

    public void setNewAboutToBeSetTarget(LivingEntity target) {
        newTarget = target;
    }
}
