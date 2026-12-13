package com.flameforge.essentialcraft5.shim.client.event;

import com.flameforge.essentialcraft5.shim.bus.api.Event;
import com.flameforge.essentialcraft5.shim.bus.api.ICancellableEvent;

public abstract class CustomizeGuiOverlayEvent extends Event {
    public static final class BossEventProgress extends CustomizeGuiOverlayEvent implements ICancellableEvent {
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
