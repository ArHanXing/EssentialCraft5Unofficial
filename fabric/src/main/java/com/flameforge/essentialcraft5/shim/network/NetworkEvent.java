package com.flameforge.essentialcraft5.shim.network;

import net.minecraft.server.level.ServerPlayer;

public final class NetworkEvent {
    private NetworkEvent() {
    }

    public static final class Context {
        private final ServerPlayer sender;

        public Context(ServerPlayer sender) {
            this.sender = sender;
        }

        public ServerPlayer getSender() {
            return sender;
        }
    }
}
