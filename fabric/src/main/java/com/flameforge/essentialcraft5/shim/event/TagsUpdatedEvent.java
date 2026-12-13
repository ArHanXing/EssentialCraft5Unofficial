package com.flameforge.essentialcraft5.shim.event;

import com.flameforge.essentialcraft5.shim.eventbus.api.Event;
import net.minecraft.core.RegistryAccess;

public final class TagsUpdatedEvent extends Event {
    public enum UpdateCause { SERVER_DATA_LOAD, CLIENT_PACKET_RECEIVED }

    private final RegistryAccess registries;
    private final UpdateCause cause;

    public TagsUpdatedEvent(RegistryAccess registries, boolean client, boolean integrated) {
        this.registries = registries;
        this.cause = client ? UpdateCause.CLIENT_PACKET_RECEIVED : UpdateCause.SERVER_DATA_LOAD;
    }

    public UpdateCause getUpdateCause() {
        return cause;
    }

    public RegistryAccess getRegistryAccess() {
        return registries;
    }
}
