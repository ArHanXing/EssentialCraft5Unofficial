package com.flameforge.essentialcraft5.shim.client.event;

import com.flameforge.essentialcraft5.shim.eventbus.api.Event;

public abstract class ClientPlayerNetworkEvent extends Event {
    public static final class LoggingIn extends ClientPlayerNetworkEvent {
    }

    public static final class LoggingOut extends ClientPlayerNetworkEvent {
    }

    public static final class Clone extends ClientPlayerNetworkEvent {
    }
}
