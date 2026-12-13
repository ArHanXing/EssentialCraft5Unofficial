package com.flameforge.essentialcraft5.mixin.world;

import com.llamalad7.mixinextras.injector.ModifyExpressionValue;
import com.llamalad7.mixinextras.sugar.Local;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.crafting.RepairItemRecipe;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;

@Mixin(RepairItemRecipe.class)
abstract class RepairItemRecipeMixin {
    @ModifyExpressionValue(method = "matches(Lnet/minecraft/world/inventory/CraftingContainer;Lnet/minecraft/world/level/Level;)Z",
            at = @At(value = "INVOKE", target = "Lnet/minecraft/world/item/Item;canBeDepleted()Z"), require = 1)
    private boolean essentialcraft5$matches(boolean original, @Local(index = 6) ItemStack first) {
        return original && first.getItem().isRepairable(first);
    }

    @ModifyExpressionValue(method = "assemble(Lnet/minecraft/world/inventory/CraftingContainer;Lnet/minecraft/core/RegistryAccess;)Lnet/minecraft/world/item/ItemStack;",
            at = @At(value = "INVOKE", target = "Lnet/minecraft/world/item/Item;canBeDepleted()Z", ordinal = 0), require = 1)
    private boolean essentialcraft5$scan(boolean original, @Local(index = 6) ItemStack first) {
        return original && first.getItem().isRepairable(first);
    }

    @ModifyExpressionValue(method = "assemble(Lnet/minecraft/world/inventory/CraftingContainer;Lnet/minecraft/core/RegistryAccess;)Lnet/minecraft/world/item/ItemStack;",
            at = @At(value = "INVOKE", target = "Lnet/minecraft/world/item/Item;canBeDepleted()Z", ordinal = 1), require = 1)
    private boolean essentialcraft5$assemble(boolean original, @Local(index = 4) ItemStack first) {
        return original && first.getItem().isRepairable(first);
    }
}
