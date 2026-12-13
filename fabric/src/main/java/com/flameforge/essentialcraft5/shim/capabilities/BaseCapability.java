package com.flameforge.essentialcraft5.shim.capabilities;

import net.minecraft.resources.ResourceLocation;

import java.util.Map;
import java.util.Objects;
import java.util.function.Supplier;

public abstract class BaseCapability<T, C> {
    private final ResourceLocation name;
    private final Class<T> type;
    private final Class<C> context;

    BaseCapability(ResourceLocation name, Class<T> type, Class<C> context) {
        this.name = Objects.requireNonNull(name);
        this.type = Objects.requireNonNull(type);
        this.context = Objects.requireNonNull(context);
    }

    public final ResourceLocation name() {
        return name;
    }

    public final Class<T> typeClass() {
        return type;
    }

    public final Class<C> contextClass() {
        return context;
    }

    @SuppressWarnings("unchecked")
    static <A extends BaseCapability<?, ?>, B extends A> B resolve(Map<ResourceLocation, A> registry,
            ResourceLocation name, Class<?> type, Class<?> context, Supplier<B> factory) {
        A capability = registry.computeIfAbsent(name, key -> factory.get());
        if (capability.typeClass() != type || capability.contextClass() != context) {
            throw new IllegalArgumentException("能力的类型或上下文与已有注册不符：" + name);
        }
        return (B) capability;
    }
}
