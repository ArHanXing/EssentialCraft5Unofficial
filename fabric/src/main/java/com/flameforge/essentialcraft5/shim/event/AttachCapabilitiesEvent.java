package com.flameforge.essentialcraft5.shim.event;

import com.flameforge.essentialcraft5.shim.common.capabilities.ICapabilityProvider;
import com.flameforge.essentialcraft5.shim.eventbus.api.GenericEvent;
import net.minecraft.resources.ResourceLocation;

import java.util.ArrayList;
import java.util.Collections;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Objects;

public final class AttachCapabilitiesEvent<T> extends GenericEvent<T> {
    private final T object;
    private final Map<ResourceLocation, ICapabilityProvider> providers = new LinkedHashMap<>();
    private final List<Runnable> listeners = new ArrayList<>();

    public AttachCapabilitiesEvent(Class<T> type, T object) {
        super(type);
        this.object = type.cast(Objects.requireNonNull(object));
    }

    public T getObject() {
        return object;
    }

    public void addCapability(ResourceLocation id, ICapabilityProvider provider) {
        if (providers.putIfAbsent(Objects.requireNonNull(id), Objects.requireNonNull(provider)) != null) {
            throw new IllegalStateException("能力重复挂载：" + id);
        }
    }

    public Map<ResourceLocation, ICapabilityProvider> getCapabilities() {
        return Collections.unmodifiableMap(providers);
    }

    public void addListener(Runnable listener) {
        listeners.add(Objects.requireNonNull(listener));
    }

    public List<Runnable> getListeners() {
        return Collections.unmodifiableList(listeners);
    }
}
