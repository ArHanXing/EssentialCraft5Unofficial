package com.flameforge.essentialcraft5.mixin.seal;

import com.flameforge.essentialcraft5.entity.boss.seal.CalamitySeal;
import com.flameforge.essentialcraft5.shim.common.extensions.IForgeItemStack;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.enchantment.Enchantment;
import org.spongepowered.asm.mixin.Mixin;

import java.util.Map;

@Mixin(ItemStack.class)
abstract class ItemStackSealMixin implements IForgeItemStack {
    @Override
    public int getEnchantmentLevel(Enchantment enchantment) {
        ItemStack stack = (ItemStack) (Object) this;
        return CalamitySeal.level(stack, enchantment, stack.getItem().getEnchantmentLevel(stack, enchantment));
    }

    @Override
    public Map<Enchantment, Integer> getAllEnchantments() {
        ItemStack stack = (ItemStack) (Object) this;
        return CalamitySeal.filterEffects(stack, stack.getItem().getAllEnchantments(stack));
    }
}
