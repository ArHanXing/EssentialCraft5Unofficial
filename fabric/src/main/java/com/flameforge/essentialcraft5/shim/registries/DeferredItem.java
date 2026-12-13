package com.flameforge.essentialcraft5.shim.registries;

import net.minecraft.core.registries.Registries;
import net.minecraft.resources.ResourceKey;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.item.Item;
import net.minecraft.world.level.ItemLike;

public final class DeferredItem<I extends Item> extends DeferredHolder<Item, I> implements ItemLike {
    DeferredItem(ResourceLocation id) {
        super(ResourceKey.create(Registries.ITEM, id));
    }

    @Override
    public I asItem() {
        return get();
    }
}
