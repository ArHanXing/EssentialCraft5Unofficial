package com.flameforge.essentialcraft5.shim.capabilities;

import com.flameforge.essentialcraft5.shim.bus.api.Event;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.ItemLike;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.entity.BlockEntityType;

import java.util.Objects;

public final class RegisterCapabilitiesEvent extends Event {
    public <T, C, B extends BlockEntity> void registerBlockEntity(BlockCapability<T, C> capability,
            BlockEntityType<B> type, ICapabilityProvider<? super B, C, T> provider) {
        capability.register(Objects.requireNonNull(type), Objects.requireNonNull(provider));
    }

    public <T, C, E extends Entity> void registerEntity(EntityCapability<T, C> capability,
            EntityType<E> type, ICapabilityProvider<? super E, C, T> provider) {
        capability.register(Objects.requireNonNull(type), Objects.requireNonNull(provider));
    }

    public <T, C> void registerItem(ItemCapability<T, C> capability, ICapabilityProvider<ItemStack, C, T> provider,
                                     ItemLike... items) {
        if (items.length == 0) {
            throw new IllegalArgumentException("至少要登记一种物品");
        }
        for (ItemLike item : items) {
            capability.register(item.asItem(), Objects.requireNonNull(provider));
        }
    }
}
