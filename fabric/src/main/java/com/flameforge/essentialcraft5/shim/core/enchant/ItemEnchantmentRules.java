package com.flameforge.essentialcraft5.shim.core.enchant;

import com.flameforge.essentialcraft5.shim.core.ShimLoading;
import net.minecraft.core.Holder;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.enchantment.Enchantment;

public final class ItemEnchantmentRules {
    private ItemEnchantmentRules() {
    }

    public static boolean applies(ItemStack stack) {
        var id = BuiltInRegistries.ITEM.getKey(stack.getItem());
        return id != null && ShimLoading.MOD_ID.equals(id.getNamespace());
    }

    public static boolean supported(boolean allowed, ItemStack stack, Holder<Enchantment> enchantment) {
        return allowed && (!applies(stack) || stack.supportsEnchantment(enchantment));
    }
}
