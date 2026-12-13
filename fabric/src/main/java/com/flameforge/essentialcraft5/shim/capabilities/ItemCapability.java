package com.flameforge.essentialcraft5.shim.capabilities;

import com.flameforge.essentialcraft5.shim.core.transfer.TransferEndpoints;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import org.jetbrains.annotations.Nullable;

import java.util.ArrayList;
import java.util.IdentityHashMap;
import java.util.List;
import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;

public final class ItemCapability<T, C> extends BaseCapability<T, C> {
    private static final Map<ResourceLocation, ItemCapability<?, ?>> TYPES = new ConcurrentHashMap<>();
    private final Map<Item, List<ICapabilityProvider<ItemStack, C, T>>> providers = new IdentityHashMap<>();

    private ItemCapability(ResourceLocation name, Class<T> type, Class<C> context) {
        super(name, type, context);
    }

    public static <T, C> ItemCapability<T, C> create(ResourceLocation name, Class<T> type, Class<C> context) {
        return resolve(TYPES, name, type, context, () -> new ItemCapability<>(name, type, context));
    }

    public static <T> ItemCapability<T, Void> createVoid(ResourceLocation name, Class<T> type) {
        return create(name, type, void.class);
    }

    void register(Item item, ICapabilityProvider<ItemStack, C, T> provider) {
        providers.computeIfAbsent(item, key -> new ArrayList<>()).add(provider);
    }

    public @Nullable T getCapability(ItemStack stack, C context) {
        if (stack.isEmpty()) {
            return null;
        }
        for (var provider : providers.getOrDefault(stack.getItem(), List.of())) {
            T result = provider.getCapability(stack, context);
            if (result != null) {
                return result;
            }
        }
        return this == Capabilities.ItemHandler.ITEM ? typeClass().cast(TransferEndpoints.container(stack)) : null;
    }
}
