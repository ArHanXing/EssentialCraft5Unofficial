package com.flameforge.essentialcraft5.shim.registries;

import net.minecraft.core.Registry;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.resources.ResourceKey;
import net.minecraft.resources.ResourceLocation;

import java.util.Objects;
import java.util.function.Consumer;
import java.util.function.Supplier;

public final class RegistryObject<T> implements Supplier<T> {
    private final ResourceKey<T> key;
    private final Supplier<T> lookup;
    private volatile T value;

    RegistryObject(ResourceKey<T> key, Supplier<T> lookup) {
        this.key = key;
        this.lookup = lookup;
    }

    @SuppressWarnings("unchecked")
    private static <T> ResourceKey<T> entryKey(ResourceLocation id, ResourceKey<? extends Registry<? super T>> registry) {
        return ResourceKey.create((ResourceKey<? extends Registry<T>>) registry, id);
    }

    static <T> RegistryObject<T> pending(ResourceLocation id, ResourceKey<? extends Registry<? super T>> registry) {
        return new RegistryObject<>(entryKey(id, registry), null);
    }

    public static <T> RegistryObject<T> create(ResourceLocation id, ForgeRegistries.View<T> registry) {
        return new RegistryObject<>(ResourceKey.create(registry.key(), id), () -> registry.getValue(id));
    }

    public static <T> RegistryObject<T> create(ResourceLocation id, ResourceKey<? extends Registry<? super T>> registry,
                                               String modId) {
        ResourceKey<T> key = entryKey(id, registry);
        return new RegistryObject<>(key, () -> {
            Registry<?> entries = BuiltInRegistries.REGISTRY.get(registry.location());
            if (entries == null || !entries.containsKey(id)) {
                return null;
            }
            @SuppressWarnings("unchecked") T entry = (T) entries.get(id);
            return entry;
        });
    }

    public ResourceLocation getId() {
        return key.location();
    }

    public ResourceKey<T> getKey() {
        return key;
    }

    public boolean isPresent() {
        return resolve() != null;
    }

    public void ifPresent(Consumer<? super T> action) {
        T entry = resolve();
        if (entry != null) {
            action.accept(entry);
        }
    }

    private T resolve() {
        T entry = value;
        if (entry == null && lookup != null) {
            entry = lookup.get();
            if (entry != null) {
                value = entry;
            }
        }
        return entry;
    }

    void bind(T entry) {
        if (value != null) {
            throw new IllegalStateException("重复注册 " + getId());
        }
        value = Objects.requireNonNull(entry);
    }

    @Override
    public T get() {
        T entry = resolve();
        if (entry == null) {
            throw new IllegalStateException("尚未注册 " + getId());
        }
        return entry;
    }
}
