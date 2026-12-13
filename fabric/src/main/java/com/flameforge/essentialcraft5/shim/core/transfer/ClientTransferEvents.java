package com.flameforge.essentialcraft5.shim.core.transfer;

import com.flameforge.essentialcraft5.shim.capabilities.CapabilityLifetime;
import net.fabricmc.api.EnvType;
import net.fabricmc.api.Environment;
import net.fabricmc.fabric.api.client.event.lifecycle.v1.ClientBlockEntityEvents;

@Environment(EnvType.CLIENT)
public final class ClientTransferEvents {
    private ClientTransferEvents() {
    }

    public static void register() {
        ClientBlockEntityEvents.BLOCK_ENTITY_LOAD.register((entity, level) -> CapabilityLifetime.load(entity));
        ClientBlockEntityEvents.BLOCK_ENTITY_UNLOAD.register((entity, level) -> CapabilityLifetime.unload(entity));
    }
}
