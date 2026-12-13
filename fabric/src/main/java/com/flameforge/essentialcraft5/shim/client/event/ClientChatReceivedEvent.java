package com.flameforge.essentialcraft5.shim.client.event;

import com.flameforge.essentialcraft5.shim.eventbus.api.Cancelable;
import com.flameforge.essentialcraft5.shim.eventbus.api.Event;
import net.minecraft.network.chat.Component;

@Cancelable
public abstract class ClientChatReceivedEvent extends Event {
    private final Component message;

    private ClientChatReceivedEvent(Component message) {
        this.message = message;
    }

    public Component getMessage() {
        return message;
    }

    public static final class System extends ClientChatReceivedEvent {
        private final boolean overlay;

        public System(Component message, boolean overlay) {
            super(message);
            this.overlay = overlay;
        }

        public boolean isOverlay() {
            return overlay;
        }
    }
}
