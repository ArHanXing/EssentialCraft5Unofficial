package com.flameforge.essentialcraft5.shim.network.event;

import com.flameforge.essentialcraft5.shim.bus.api.Event;
import com.flameforge.essentialcraft5.shim.network.registration.PayloadRegistrar;

public final class RegisterPayloadHandlersEvent extends Event {
    public PayloadRegistrar registrar(String version) {
        return new PayloadRegistrar(version);
    }
}
