package com.flameforge.essentialcraft5.mixin.seal;

import com.flameforge.essentialcraft5.shim.core.enchant.ItemEnchantmentRules;
import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.llamalad7.mixinextras.injector.wrapoperation.WrapOperation;
import com.llamalad7.mixinextras.sugar.Local;
import net.minecraft.core.Holder;
import net.minecraft.world.inventory.AnvilMenu;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.enchantment.Enchantment;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;

@Mixin(AnvilMenu.class)
abstract class AnvilEnchantmentMixin {
    @WrapOperation(method = "createResult", at = @At(value = "INVOKE",
            target = "Lnet/minecraft/world/item/enchantment/Enchantment;canEnchant(Lnet/minecraft/world/item/ItemStack;)Z"), require = 1)
    private boolean ec5$anvilSupport(Enchantment enchantment, ItemStack stack, Operation<Boolean> original,
                                     @Local(ordinal = 0) Holder<Enchantment> holder) {
        return ItemEnchantmentRules.supported(original.call(enchantment, stack), stack, holder);
    }
}
