package com.flameforge.essentialcraft5.shim.client.event;

import com.flameforge.essentialcraft5.shim.bus.api.Event;

public abstract class ClientTickEvent extends Event {
    public static final class Pre extends ClientTickEvent {
    }

    public static final class Post extends ClientTickEvent {
    }
}
