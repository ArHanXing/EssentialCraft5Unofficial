package com.flameforge.essentialcraft5.shim.core.wire;

import com.flameforge.essentialcraft5.shim.client.event.ClientPlayerNetworkEvent;
import com.flameforge.essentialcraft5.shim.event.entity.player.ItemTooltipEvent;
import com.flameforge.essentialcraft5.shim.event.level.LevelEvent;
import net.fabricmc.fabric.api.client.event.lifecycle.v1.ClientWorldEvents;
import net.fabricmc.fabric.api.client.item.v1.ItemTooltipCallback;
import net.minecraft.client.Minecraft;
import net.minecraft.client.multiplayer.ClientLevel;

import static com.flameforge.essentialcraft5.shim.core.ShimLoading.GAME_BUS;

public final class ClientPlayerEvents {
    private static ClientLevel current;

    private ClientPlayerEvents() {
    }

    public static void register() {
        ItemTooltipCallback.EVENT.register((stack, context, flags, tooltip) ->
                GAME_BUS.post(new ItemTooltipEvent(stack, Minecraft.getInstance().player, tooltip, flags, context)));
        ClientWorldEvents.AFTER_CLIENT_WORLD_CHANGE.register((client, level) -> updateLevel(level));
    }

    public static void onLevelCleared() {
        if (current != null) {
            updateLevel(null);
            GAME_BUS.post(new ClientPlayerNetworkEvent.LoggingOut());
        }
    }

    private static void updateLevel(ClientLevel level) {
        ClientLevel previous = current;
        current = level;
        if (previous != null && previous != level) {
            GAME_BUS.post(new LevelEvent.Unload(previous));
        }
    }
}
