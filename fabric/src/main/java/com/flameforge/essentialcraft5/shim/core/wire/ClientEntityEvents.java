package com.flameforge.essentialcraft5.shim.core.wire;

import com.flameforge.essentialcraft5.shim.core.ShimLoading;
import com.flameforge.essentialcraft5.shim.event.entity.EntityJoinLevelEvent;

import static net.fabricmc.fabric.api.client.event.lifecycle.v1.ClientEntityEvents.ENTITY_LOAD;
import static net.fabricmc.fabric.api.client.event.lifecycle.v1.ClientEntityEvents.ENTITY_UNLOAD;

public final class ClientEntityEvents {
    private ClientEntityEvents() {
    }

    public static void register() {
        ENTITY_LOAD.register((entity, level) -> {
            ShimLoading.GAME_BUS.post(new EntityJoinLevelEvent(entity, level));
            EntityEvents.membership(entity, true);
        });
        ENTITY_UNLOAD.register((entity, level) -> EntityEvents.membership(entity, false));
    }
}
