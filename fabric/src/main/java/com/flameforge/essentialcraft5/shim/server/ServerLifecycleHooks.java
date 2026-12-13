package com.flameforge.essentialcraft5.shim.server;

import com.flameforge.essentialcraft5.shim.event.server.ServerStartedEvent;
import com.flameforge.essentialcraft5.shim.event.server.ServerStartingEvent;
import com.flameforge.essentialcraft5.shim.event.server.ServerStoppedEvent;
import com.flameforge.essentialcraft5.shim.event.server.ServerStoppingEvent;
import net.fabricmc.fabric.api.event.lifecycle.v1.ServerLifecycleEvents;
import net.minecraft.server.MinecraftServer;

import static com.flameforge.essentialcraft5.shim.core.ShimLoading.GAME_BUS;

public final class ServerLifecycleHooks {
    private static volatile MinecraftServer current;

    private ServerLifecycleHooks() {
    }

    public static MinecraftServer getCurrentServer() {
        return current;
    }

    public static void register() {
        ServerLifecycleEvents.SERVER_STARTING.register(server -> current = server);
        // 到 STARTED 才能从监听里拿到维度。
        ServerLifecycleEvents.SERVER_STARTED.register(server -> {
            GAME_BUS.post(new ServerStartingEvent(server));
            GAME_BUS.post(new ServerStartedEvent(server));
        });
        ServerLifecycleEvents.SERVER_STOPPING.register(server -> GAME_BUS.post(new ServerStoppingEvent(server)));
        ServerLifecycleEvents.SERVER_STOPPED.register(server -> {
            try {
                GAME_BUS.post(new ServerStoppedEvent(server));
            } finally {
                if (current == server) {
                    current = null;
                }
            }
        });
    }
}
