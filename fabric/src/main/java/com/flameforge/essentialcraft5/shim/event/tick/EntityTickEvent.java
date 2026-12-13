package com.flameforge.essentialcraft5.shim.event.tick;

import com.flameforge.essentialcraft5.shim.event.entity.EntityEvent;
import com.flameforge.essentialcraft5.shim.bus.api.ICancellableEvent;
import net.minecraft.world.entity.Entity;

public abstract class EntityTickEvent extends EntityEvent {
    protected EntityTickEvent(Entity entity) {
        super(entity);
    }

    public static final class Pre extends EntityTickEvent implements ICancellableEvent {
        public Pre(Entity entity) {
            super(entity);
        }
    }

    public static final class Post extends EntityTickEvent {
        public Post(Entity entity) {
            super(entity);
        }
    }
}
