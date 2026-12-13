package com.flameforge.essentialcraft5.shim.core.transfer;

import net.fabricmc.api.EnvType;
import net.fabricmc.api.Environment;
import net.fabricmc.fabric.api.client.event.lifecycle.v1.ClientBlockEntityEvents;

@Environment(EnvType.CLIENT)
public final class ClientTransferEvents {
    private ClientTransferEvents() {
    }

    public static void register() {
        ClientBlockEntityEvents.BLOCK_ENTITY_LOAD.register((entity, level) -> TransferEndpoints.load(entity));
        ClientBlockEntityEvents.BLOCK_ENTITY_UNLOAD.register((entity, level) -> TransferEndpoints.unload(entity));
    }
}
