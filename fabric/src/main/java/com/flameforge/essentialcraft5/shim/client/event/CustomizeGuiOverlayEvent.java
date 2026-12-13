package com.flameforge.essentialcraft5.shim.client.event;

import com.flameforge.essentialcraft5.shim.eventbus.api.Cancelable;
import com.flameforge.essentialcraft5.shim.eventbus.api.Event;

public abstract class CustomizeGuiOverlayEvent extends Event {
    @Cancelable
    public static final class BossEventProgress extends CustomizeGuiOverlayEvent {
        private final int y;
        private final int increment;

        public BossEventProgress(int y, int increment) {
            this.y = y;
            this.increment = increment;
        }

        public int getY() {
            return y;
        }

        public int getIncrement() {
            return increment;
        }
    }
}
