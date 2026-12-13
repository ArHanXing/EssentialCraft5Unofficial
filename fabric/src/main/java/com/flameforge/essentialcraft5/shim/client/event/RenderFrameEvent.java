package com.flameforge.essentialcraft5.shim.client.event;

import com.flameforge.essentialcraft5.shim.bus.api.Event;
import net.minecraft.client.DeltaTracker;

public abstract class RenderFrameEvent extends Event {
    private final DeltaTracker partialTick;

    private RenderFrameEvent(DeltaTracker partialTick) {
        this.partialTick = partialTick;
    }

    public DeltaTracker getPartialTick() {
        return partialTick;
    }

    public static final class Pre extends RenderFrameEvent {
        public Pre(DeltaTracker partialTick) {
            super(partialTick);
        }
    }

    public static final class Post extends RenderFrameEvent {
        public Post(DeltaTracker partialTick) {
            super(partialTick);
        }
    }
}
