package com.flameforge.essentialcraft5.shim.client.event;

import com.flameforge.essentialcraft5.shim.client.gui.overlay.NamedGuiOverlay;
import com.flameforge.essentialcraft5.shim.eventbus.api.Cancelable;
import com.flameforge.essentialcraft5.shim.eventbus.api.Event;
import com.mojang.blaze3d.platform.Window;
import net.minecraft.client.gui.GuiGraphics;

public abstract class RenderGuiOverlayEvent extends Event {
    private final Window window;
    private final GuiGraphics graphics;
    private final float partialTick;
    private final NamedGuiOverlay overlay;

    private RenderGuiOverlayEvent(Window window, GuiGraphics graphics, float partialTick, NamedGuiOverlay overlay) {
        this.window = window;
        this.graphics = graphics;
        this.partialTick = partialTick;
        this.overlay = overlay;
    }

    public Window getWindow() {
        return window;
    }

    public GuiGraphics getGuiGraphics() {
        return graphics;
    }

    public float getPartialTick() {
        return partialTick;
    }

    public NamedGuiOverlay getOverlay() {
        return overlay;
    }

    @Cancelable
    public static final class Pre extends RenderGuiOverlayEvent {
        public Pre(Window window, GuiGraphics graphics, float partialTick, NamedGuiOverlay overlay) {
            super(window, graphics, partialTick, overlay);
        }
    }

    public static final class Post extends RenderGuiOverlayEvent {
        public Post(Window window, GuiGraphics graphics, float partialTick, NamedGuiOverlay overlay) {
            super(window, graphics, partialTick, overlay);
        }
    }
}
