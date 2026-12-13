package com.flameforge.essentialcraft5.shim.common.capabilities;

import com.flameforge.essentialcraft5.shim.common.util.LazyOptional;

public final class Capability<T> {
    private final Class<T> type;
    private volatile boolean registered;

    Capability(Class<T> type) {
        this.type = type;
    }

    void register() {
        registered = true;
    }

    public boolean isRegistered() {
        return registered;
    }

    public String getName() {
        return type.getName().replace('.', '/');
    }

    public <U> LazyOptional<U> orEmpty(Capability<U> requested, LazyOptional<T> value) {
        return requested == this ? value.cast() : LazyOptional.empty();
    }
}
