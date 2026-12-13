package com.flameforge.essentialcraft5.shim.event.server;

import net.minecraft.server.MinecraftServer;

public final class ServerStoppedEvent extends ServerLifecycleEvent {
    public ServerStoppedEvent(MinecraftServer server) {
        super(server);
    }
}
