package com.flameforge.essentialcraft5.shim.client.event;

import com.flameforge.essentialcraft5.shim.eventbus.api.Event;
import net.fabricmc.fabric.api.client.rendering.v1.ColorProviderRegistry;
import net.minecraft.client.color.block.BlockColor;
import net.minecraft.client.color.item.ItemColor;
import net.minecraft.world.level.ItemLike;

public abstract class RegisterColorHandlersEvent extends Event {
    public static final class Block extends RegisterColorHandlersEvent {
        public void register(BlockColor color, net.minecraft.world.level.block.Block... blocks) {
            ColorProviderRegistry.BLOCK.register(color, blocks);
        }
    }

    public static final class Item extends RegisterColorHandlersEvent {
        public void register(ItemColor color, ItemLike... items) {
            ColorProviderRegistry.ITEM.register(color, items);
        }
    }
}
