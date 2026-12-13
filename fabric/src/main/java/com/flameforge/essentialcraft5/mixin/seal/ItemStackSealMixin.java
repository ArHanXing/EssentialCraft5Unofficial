package com.flameforge.essentialcraft5.mixin.seal;

import com.flameforge.essentialcraft5.entity.boss.seal.CalamitySeal;
import com.flameforge.essentialcraft5.shim.common.extensions.IItemStackExtension;
import net.minecraft.core.Holder;
import net.minecraft.core.HolderLookup;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.enchantment.Enchantment;
import net.minecraft.world.item.enchantment.ItemEnchantments;
import org.spongepowered.asm.mixin.Mixin;

@Mixin(ItemStack.class)
abstract class ItemStackSealMixin implements IItemStackExtension {
    @Override
    public int getEnchantmentLevel(Holder<Enchantment> enchantment) {
        ItemStack stack = (ItemStack) (Object) this;
        return CalamitySeal.level(stack, enchantment, CalamitySeal.unsealedLevel(stack, enchantment));
    }

    @Override
    public ItemEnchantments getAllEnchantments(HolderLookup.RegistryLookup<Enchantment> lookup) {
        ItemStack stack = (ItemStack) (Object) this;
        return CalamitySeal.filterEffects(stack, CalamitySeal.unsealedEnchantments(stack, lookup));
    }
}
