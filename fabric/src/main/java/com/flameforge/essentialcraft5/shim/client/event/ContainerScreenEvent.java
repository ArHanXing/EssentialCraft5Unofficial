package com.flameforge.essentialcraft5.shim.client.event;

import com.flameforge.essentialcraft5.shim.eventbus.api.Event;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.screens.inventory.AbstractContainerScreen;

public abstract class ContainerScreenEvent extends Event {
    private final AbstractContainerScreen<?> screen;

    private ContainerScreenEvent(AbstractContainerScreen<?> screen) {
        this.screen = screen;
    }

    public AbstractContainerScreen<?> getContainerScreen() {
        return screen;
    }

    public abstract static class Render extends ContainerScreenEvent {
        private final GuiGraphics graphics;

        private Render(AbstractContainerScreen<?> screen, GuiGraphics graphics) {
            super(screen);
            this.graphics = graphics;
        }

        public GuiGraphics getGuiGraphics() {
            return graphics;
        }

        public static final class Foreground extends Render {
            public Foreground(AbstractContainerScreen<?> screen, GuiGraphics graphics) {
                super(screen, graphics);
            }
        }
    }
}
