package com.flameforge.essentialcraft5.shim.client.event;

import com.flameforge.essentialcraft5.shim.bus.api.Event;
import com.flameforge.essentialcraft5.shim.bus.api.ICancellableEvent;
import net.minecraft.client.DeltaTracker;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.resources.ResourceLocation;

public abstract class RenderGuiLayerEvent extends Event {
    private final GuiGraphics graphics;
    private final DeltaTracker partialTick;
    private final ResourceLocation name;

    private RenderGuiLayerEvent(GuiGraphics graphics, DeltaTracker partialTick, ResourceLocation name) {
        this.graphics = graphics;
        this.partialTick = partialTick;
        this.name = name;
    }

    public GuiGraphics getGuiGraphics() {
        return graphics;
    }

    public DeltaTracker getPartialTick() {
        return partialTick;
    }

    public ResourceLocation getName() {
        return name;
    }

    public static final class Pre extends RenderGuiLayerEvent implements ICancellableEvent {
        public Pre(GuiGraphics graphics, DeltaTracker partialTick, ResourceLocation name) {
            super(graphics, partialTick, name);
        }
    }

    public static final class Post extends RenderGuiLayerEvent {
        public Post(GuiGraphics graphics, DeltaTracker partialTick, ResourceLocation name) {
            super(graphics, partialTick, name);
        }
    }
}
