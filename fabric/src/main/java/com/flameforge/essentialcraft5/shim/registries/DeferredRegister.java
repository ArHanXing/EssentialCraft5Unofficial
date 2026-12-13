package com.flameforge.essentialcraft5.shim.registries;

import com.flameforge.essentialcraft5.shim.eventbus.api.IEventBus;
import net.minecraft.core.Registry;
import net.minecraft.resources.ResourceKey;
import net.minecraft.resources.ResourceLocation;

import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Set;
import java.util.function.Consumer;
import java.util.function.Supplier;

public final class DeferredRegister<T> {
    private final ResourceKey<? extends Registry<T>> key;
    private final String namespace;
    private final Set<String> names = new HashSet<>();
    private final List<Consumer<RegisterEvent>> pending = new ArrayList<>();
    private boolean attached;

    private DeferredRegister(ResourceKey<? extends Registry<T>> key, String namespace) {
        this.key = key;
        this.namespace = namespace;
    }

    public static <T> DeferredRegister<T> create(ResourceKey<? extends Registry<T>> key, String namespace) {
        return new DeferredRegister<>(key, namespace);
    }

    public static <T> DeferredRegister<T> create(ForgeRegistries.View<T> registry, String namespace) {
        return create(registry.key(), namespace);
    }

    public <I extends T> RegistryObject<I> register(String name, Supplier<? extends I> factory) {
        if (attached || !names.add(name)) {
            throw new IllegalStateException("重复或过晚的注册：" + key.location() + "/" + name);
        }
        ResourceLocation id = new ResourceLocation(namespace, name);
        RegistryObject<I> ref = RegistryObject.pending(id, key);
        pending.add(event -> ref.bind(event.put(key, id, factory.get())));
        return ref;
    }

    public void register(IEventBus bus) {
        if (attached) {
            throw new IllegalStateException("重复绑定 " + key.location());
        }
        attached = true;
        RegisterEvent.enqueue(bus, key, event -> {
            pending.forEach(entry -> entry.accept(event));
            pending.clear();
        });
    }
}
