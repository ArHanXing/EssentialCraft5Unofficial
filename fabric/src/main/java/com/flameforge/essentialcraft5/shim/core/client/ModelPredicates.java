package com.flameforge.essentialcraft5.shim.core.client;

import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.client.renderer.item.ClampedItemPropertyFunction;
import net.minecraft.client.renderer.item.ItemProperties;
import net.minecraft.client.renderer.item.ItemPropertyFunction;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;

public final class ModelPredicates {
    private ModelPredicates() {
    }

    public static void register(Item item, ResourceLocation id, ItemPropertyFunction value) {
        ItemProperties.register(item, id, new ClampedItemPropertyFunction() {
            // 饰品模型索引含形态和底纹，不能按原版的 0 到 1 截断。
            @Override
            public float call(ItemStack stack, ClientLevel level, LivingEntity entity, int seed) {
                return value.call(stack, level, entity, seed);
            }

            @Override
            public float unclampedCall(ItemStack stack, ClientLevel level, LivingEntity entity, int seed) {
                return value.call(stack, level, entity, seed);
            }
        });
    }
}
