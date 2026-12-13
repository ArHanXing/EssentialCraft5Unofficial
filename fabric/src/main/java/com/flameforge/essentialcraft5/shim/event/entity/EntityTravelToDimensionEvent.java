package com.flameforge.essentialcraft5.shim.event.entity;

import com.flameforge.essentialcraft5.shim.bus.api.ICancellableEvent;
import net.minecraft.resources.ResourceKey;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.level.Level;

public class EntityTravelToDimensionEvent extends EntityEvent implements ICancellableEvent {
    private final ResourceKey<Level> dimension;

    public EntityTravelToDimensionEvent(Entity entity, ResourceKey<Level> dimension) {
        super(entity);
        this.dimension = dimension;
    }

    public ResourceKey<Level> getDimension() {
        return dimension;
    }
}
