package com.flameforge.essentialcraft5.shim.registries;

import net.minecraft.core.registries.Registries;
import net.minecraft.resources.ResourceKey;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.item.Item;
import net.minecraft.world.level.ItemLike;
import net.minecraft.world.level.block.Block;

public final class DeferredBlock<B extends Block> extends DeferredHolder<Block, B> implements ItemLike {
    private DeferredBlock(ResourceLocation id) {
        super(ResourceKey.create(Registries.BLOCK, id));
    }

    public static <B extends Block> DeferredBlock<B> createBlock(ResourceLocation id) {
        return new DeferredBlock<>(id);
    }

    @Override
    public Item asItem() {
        return get().asItem();
    }
}
