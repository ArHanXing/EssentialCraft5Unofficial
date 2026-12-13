package com.flameforge.essentialcraft5.shim.core.wire;

import com.flameforge.essentialcraft5.shim.event.entity.player.ItemTooltipEvent;
import com.flameforge.essentialcraft5.shim.event.level.LevelEvent;
import net.fabricmc.fabric.api.client.event.lifecycle.v1.ClientTickEvents;
import net.fabricmc.fabric.api.client.item.v1.ItemTooltipCallback;
import net.fabricmc.fabric.api.client.networking.v1.ClientPlayConnectionEvents;
import net.minecraft.client.Minecraft;
import net.minecraft.client.multiplayer.ClientLevel;

import static com.flameforge.essentialcraft5.shim.core.ShimLoading.GAME_BUS;

public final class ClientPlayerEvents {
    private static ClientLevel current;
    private static boolean connected;

    private ClientPlayerEvents() {
    }

    public static void register() {
        ItemTooltipCallback.EVENT.register((stack, flags, tooltip) ->
                GAME_BUS.post(new ItemTooltipEvent(stack, Minecraft.getInstance().player, tooltip, flags)));
        ClientPlayConnectionEvents.JOIN.register((handler, sender, client) -> {
            connected = true;
            updateLevel(client.level);
        });
        ClientPlayConnectionEvents.DISCONNECT.register((handler, client) -> {
            connected = false;
            updateLevel(null);
        });
        ClientTickEvents.START_CLIENT_TICK.register(client -> {
            if (connected) {
                updateLevel(client.level);
            }
        });
    }

    private static void updateLevel(ClientLevel level) {
        ClientLevel previous = current;
        current = level;
        if (previous != null && previous != level) {
            GAME_BUS.post(new LevelEvent.Unload(previous));
        }
    }
}
