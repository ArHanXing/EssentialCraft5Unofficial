package com.flameforge.essentialcraft5.shim.core.wire;

import com.flameforge.essentialcraft5.shim.event.TickEvent;
import net.fabricmc.fabric.api.client.event.lifecycle.v1.ClientTickEvents;
import net.fabricmc.fabric.api.client.rendering.v1.WorldRenderEvents;

import static com.flameforge.essentialcraft5.shim.core.ShimLoading.GAME_BUS;
import static com.flameforge.essentialcraft5.shim.event.TickEvent.Phase.END;
import static com.flameforge.essentialcraft5.shim.event.TickEvent.Phase.START;

public final class ClientTicks {
    private ClientTicks() {
    }

    public static void register() {
        ClientTickEvents.START_CLIENT_TICK.register(client -> GAME_BUS.post(new TickEvent.ClientTickEvent(START)));
        ClientTickEvents.END_CLIENT_TICK.register(client -> GAME_BUS.post(new TickEvent.ClientTickEvent(END)));
        WorldRenderEvents.START.register(context -> GAME_BUS.post(new TickEvent.RenderTickEvent(START)));
        WorldRenderEvents.END.register(context -> GAME_BUS.post(new TickEvent.RenderTickEvent(END)));
    }
}
