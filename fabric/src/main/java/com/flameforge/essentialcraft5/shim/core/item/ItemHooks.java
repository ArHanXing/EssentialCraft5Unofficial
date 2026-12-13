package com.flameforge.essentialcraft5.shim.core.item;

import com.flameforge.essentialcraft5.shim.core.ShimLoading;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;

import java.util.function.Consumer;

public final class ItemHooks {
    private ItemHooks() {
    }

    public static boolean local(ItemStack stack) {
        return !stack.isEmpty() && ShimLoading.MOD_ID.equals(BuiltInRegistries.ITEM.getKey(stack.getItem()).getNamespace());
    }

    public record EquippedBreak(LivingEntity wearer, Consumer<Item> callback) implements Consumer<Item> {
        @Override
        public void accept(Item item) {
            callback.accept(item);
        }
    }

    public static boolean keepInHand(ItemStack rendered, ItemStack current, boolean slotChanged, boolean matches) {
        if (current.isEmpty() || !local(rendered)) {
            return matches;
        }
        // 原版会先把内容相同的那一份换成当前引用，再比较两只手上的物品。
        ItemStack previous = matches ? current : rendered;
        return !previous.getItem().shouldCauseReequipAnimation(previous, current, slotChanged);
    }
}
