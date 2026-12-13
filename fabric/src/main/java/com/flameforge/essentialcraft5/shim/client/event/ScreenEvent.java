package com.flameforge.essentialcraft5.shim.client.event;

import com.flameforge.essentialcraft5.shim.bus.api.Event;
import com.flameforge.essentialcraft5.shim.bus.api.ICancellableEvent;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.screens.Screen;

public abstract class ScreenEvent extends Event {
    private final Screen screen;

    private ScreenEvent(Screen screen) {
        this.screen = screen;
    }

    public Screen getScreen() {
        return screen;
    }

    public static final class Opening extends ScreenEvent implements ICancellableEvent {
        public Opening(Screen screen) {
            super(screen);
        }
    }

    public abstract static class Render extends ScreenEvent {
        private final GuiGraphics graphics;
        private final int mouseX;
        private final int mouseY;

        private Render(Screen screen, GuiGraphics graphics, int mouseX, int mouseY) {
            super(screen);
            this.graphics = graphics;
            this.mouseX = mouseX;
            this.mouseY = mouseY;
        }

        public GuiGraphics getGuiGraphics() {
            return graphics;
        }

        public int getMouseX() {
            return mouseX;
        }

        public int getMouseY() {
            return mouseY;
        }

        public static final class Post extends Render {
            public Post(Screen screen, GuiGraphics graphics, int mouseX, int mouseY) {
                super(screen, graphics, mouseX, mouseY);
            }
        }
    }

    public abstract static class KeyPressed extends ScreenEvent {
        private final int keyCode;
        private final int scanCode;

        private KeyPressed(Screen screen, int keyCode, int scanCode) {
            super(screen);
            this.keyCode = keyCode;
            this.scanCode = scanCode;
        }

        public int getKeyCode() {
            return keyCode;
        }

        public int getScanCode() {
            return scanCode;
        }

        public static final class Post extends KeyPressed implements ICancellableEvent {
            public Post(Screen screen, int keyCode, int scanCode) {
                super(screen, keyCode, scanCode);
            }
        }
    }
}
