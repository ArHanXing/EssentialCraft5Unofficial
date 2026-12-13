package com.flameforge.essentialcraft5.shim.client.event;

import com.flameforge.essentialcraft5.shim.eventbus.api.Cancelable;
import com.flameforge.essentialcraft5.shim.eventbus.api.Event;
import net.minecraft.client.gui.GuiGraphics;

public abstract class RenderGuiEvent extends Event {
    private final GuiGraphics graphics;
    private final float partialTick;

    private RenderGuiEvent(GuiGraphics graphics, float partialTick) {
        this.graphics = graphics;
        this.partialTick = partialTick;
    }

    public GuiGraphics getGuiGraphics() {
        return graphics;
    }

    public float getPartialTick() {
        return partialTick;
    }

    @Cancelable
    public static final class Pre extends RenderGuiEvent {
        public Pre(GuiGraphics graphics, float partialTick) {
            super(graphics, partialTick);
        }
    }

    public static final class Post extends RenderGuiEvent {
        public Post(GuiGraphics graphics, float partialTick) {
            super(graphics, partialTick);
        }
    }
}
