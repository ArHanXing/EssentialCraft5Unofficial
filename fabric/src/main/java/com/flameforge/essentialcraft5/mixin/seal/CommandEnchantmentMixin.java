package com.flameforge.essentialcraft5.mixin.seal;

import com.flameforge.essentialcraft5.shim.core.enchant.ItemEnchantmentRules;
import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.llamalad7.mixinextras.injector.wrapoperation.WrapOperation;
import com.llamalad7.mixinextras.sugar.Local;
import net.minecraft.core.Holder;
import net.minecraft.server.commands.EnchantCommand;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.enchantment.Enchantment;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;

@Mixin(EnchantCommand.class)
abstract class CommandEnchantmentMixin {
    @WrapOperation(method = "enchant", at = @At(value = "INVOKE",
            target = "Lnet/minecraft/world/item/enchantment/Enchantment;canEnchant(Lnet/minecraft/world/item/ItemStack;)Z"), require = 1)
    private static boolean ec5$commandSupport(Enchantment enchantment, ItemStack stack, Operation<Boolean> original,
                                              @Local(argsOnly = true) Holder<Enchantment> holder) {
        return ItemEnchantmentRules.supported(original.call(enchantment, stack), stack, holder);
    }
}
