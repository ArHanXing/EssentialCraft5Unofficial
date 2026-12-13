package com.flameforge.essentialcraft5.shim.client.event;

import com.flameforge.essentialcraft5.shim.bus.api.Event;
import com.flameforge.essentialcraft5.shim.bus.api.ICancellableEvent;
import net.minecraft.client.DeltaTracker;
import net.minecraft.client.gui.GuiGraphics;

public abstract class RenderGuiEvent extends Event {
    private final GuiGraphics graphics;
    private final DeltaTracker partialTick;

    private RenderGuiEvent(GuiGraphics graphics, DeltaTracker partialTick) {
        this.graphics = graphics;
        this.partialTick = partialTick;
    }

    public GuiGraphics getGuiGraphics() {
        return graphics;
    }

    public DeltaTracker getPartialTick() {
        return partialTick;
    }

    public static final class Pre extends RenderGuiEvent implements ICancellableEvent {
        public Pre(GuiGraphics graphics, DeltaTracker partialTick) {
            super(graphics, partialTick);
        }
    }

    public static final class Post extends RenderGuiEvent {
        public Post(GuiGraphics graphics, DeltaTracker partialTick) {
            super(graphics, partialTick);
        }
    }
}
