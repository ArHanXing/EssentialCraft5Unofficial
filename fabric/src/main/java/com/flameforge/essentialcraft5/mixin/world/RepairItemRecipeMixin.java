package com.flameforge.essentialcraft5.mixin.world;

import com.llamalad7.mixinextras.injector.ModifyReturnValue;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.crafting.RepairItemRecipe;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;

@Mixin(RepairItemRecipe.class)
abstract class RepairItemRecipeMixin {
    @ModifyReturnValue(method = "canCombine", at = @At("RETURN"), require = 1)
    private static boolean essentialcraft5$repairable(boolean original, ItemStack first, ItemStack second) {
        return original && first.isRepairable() && second.isRepairable();
    }
}
