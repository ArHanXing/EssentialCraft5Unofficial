package com.flameforge.essentialcraft5.shim.capabilities;

import net.minecraft.core.Direction;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EntityType;
import org.jetbrains.annotations.Nullable;

import java.util.ArrayList;
import java.util.IdentityHashMap;
import java.util.List;
import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;

public final class EntityCapability<T, C> extends BaseCapability<T, C> {
    private static final Map<ResourceLocation, EntityCapability<?, ?>> TYPES = new ConcurrentHashMap<>();
    private final Map<EntityType<?>, List<ICapabilityProvider<Entity, C, T>>> providers = new IdentityHashMap<>();

    private EntityCapability(ResourceLocation name, Class<T> type, Class<C> context) {
        super(name, type, context);
    }

    public static <T, C> EntityCapability<T, C> create(ResourceLocation name, Class<T> type, Class<C> context) {
        return resolve(TYPES, name, type, context, () -> new EntityCapability<>(name, type, context));
    }

    public static <T> EntityCapability<T, Direction> createSided(ResourceLocation name, Class<T> type) {
        return create(name, type, Direction.class);
    }

    public static <T> EntityCapability<T, Void> createVoid(ResourceLocation name, Class<T> type) {
        return create(name, type, void.class);
    }

    @SuppressWarnings("unchecked")
    <E extends Entity> void register(EntityType<E> type, ICapabilityProvider<? super E, C, T> provider) {
        providers.computeIfAbsent(type, key -> new ArrayList<>()).add((entity, context) -> provider.getCapability((E) entity, context));
    }

    public @Nullable T getCapability(Entity entity, C context) {
        if (!entity.isRemoved()) {
            for (var provider : providers.getOrDefault(entity.getType(), List.of())) {
                T result = provider.getCapability(entity, context);
                if (result != null) {
                    return result;
                }
            }
        }
        return null;
    }
}
