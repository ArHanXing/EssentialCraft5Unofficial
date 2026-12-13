package com.flameforge.essentialcraft5.shim.common.capabilities;

import com.flameforge.essentialcraft5.shim.eventbus.api.Event;

public final class RegisterCapabilitiesEvent extends Event {
    public void register(Class<?> type) {
        CapabilityManager.get(type).register();
    }
}
