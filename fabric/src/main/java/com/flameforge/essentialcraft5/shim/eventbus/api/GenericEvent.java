package com.flameforge.essentialcraft5.shim.eventbus.api;

import java.util.Objects;

public class GenericEvent<T> extends Event {
    private final Class<T> genericType;

    protected GenericEvent(Class<T> genericType) {
        this.genericType = Objects.requireNonNull(genericType);
    }

    public final Class<T> getGenericType() {
        return genericType;
    }
}
