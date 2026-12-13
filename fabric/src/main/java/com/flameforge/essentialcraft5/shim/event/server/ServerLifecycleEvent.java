package com.flameforge.essentialcraft5.shim.event.server;

import com.flameforge.essentialcraft5.shim.eventbus.api.Event;
import net.minecraft.server.MinecraftServer;

public abstract class ServerLifecycleEvent extends Event {
    private final MinecraftServer server;

    protected ServerLifecycleEvent(MinecraftServer server) {
        this.server = server;
    }

    public MinecraftServer getServer() {
        return server;
    }
}
