package com.flameforge.essentialcraft5.shim.event.entity;

import com.flameforge.essentialcraft5.shim.bus.api.ICancellableEvent;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.level.Level;

public class EntityMountEvent extends EntityEvent implements ICancellableEvent {
    private final Entity vehicle;
    private final Level level;
    private final boolean mounting;

    public EntityMountEvent(Entity rider, Entity vehicle, Level level, boolean mounting) {
        super(rider);
        this.vehicle = vehicle;
        this.level = level;
        this.mounting = mounting;
    }

    public Entity getEntityMounting() {
        return getEntity();
    }

    public Entity getEntityBeingMounted() {
        return vehicle;
    }

    public Level getLevel() {
        return level;
    }

    public boolean isMounting() {
        return mounting;
    }

    public boolean isDismounting() {
        return !mounting;
    }
}
