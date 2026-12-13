package com.flameforge.essentialcraft5.shim.client.event;

import com.flameforge.essentialcraft5.shim.bus.api.Event;
import com.flameforge.essentialcraft5.shim.bus.api.ICancellableEvent;
import net.minecraft.world.InteractionHand;

public abstract class InputEvent extends Event {
    public static final class Key extends InputEvent {
        private final int key;
        private final int scanCode;
        private final int action;

        public Key(int key, int scanCode, int action) {
            this.key = key;
            this.scanCode = scanCode;
            this.action = action;
        }

        public int getKey() {
            return key;
        }

        public int getScanCode() {
            return scanCode;
        }

        public int getAction() {
            return action;
        }
    }

    public abstract static class MouseButton extends InputEvent {
        private final int button;
        private final int action;

        private MouseButton(int button, int action) {
            this.button = button;
            this.action = action;
        }

        public int getButton() {
            return button;
        }

        public int getAction() {
            return action;
        }

        public static final class Pre extends MouseButton implements ICancellableEvent {
            public Pre(int button, int action) {
                super(button, action);
            }
        }
    }

    public static final class MouseScrollingEvent extends InputEvent implements ICancellableEvent {
        private final double deltaX;
        private final double deltaY;

        public MouseScrollingEvent(double delta) {
            this(0, delta);
        }

        public MouseScrollingEvent(double deltaX, double deltaY) {
            this.deltaX = deltaX;
            this.deltaY = deltaY;
        }

        public double getScrollDeltaX() {
            return deltaX;
        }

        public double getScrollDeltaY() {
            return deltaY;
        }
    }

    public static final class InteractionKeyMappingTriggered extends InputEvent implements ICancellableEvent {
        private final int button;
        private final InteractionHand hand;
        private boolean swingHand = true;

        public InteractionKeyMappingTriggered(int button, InteractionHand hand) {
            this.button = button;
            this.hand = hand;
        }

        public boolean isUseItem() {
            return button == 1;
        }

        public InteractionHand getHand() {
            return hand;
        }

        public void setSwingHand(boolean swingHand) {
            this.swingHand = swingHand;
        }

        public boolean shouldSwingHand() {
            return swingHand;
        }
    }
}
