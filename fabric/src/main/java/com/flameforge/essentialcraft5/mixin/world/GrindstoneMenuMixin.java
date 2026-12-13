package com.flameforge.essentialcraft5.mixin.world;

import com.llamalad7.mixinextras.injector.ModifyExpressionValue;
import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.llamalad7.mixinextras.injector.wrapoperation.WrapOperation;
import net.minecraft.world.inventory.GrindstoneMenu;
import net.minecraft.world.item.ItemStack;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;

@Mixin(GrindstoneMenu.class)
abstract class GrindstoneMenuMixin {
    @ModifyExpressionValue(method = "mergeItems", at = @At(value = "INVOKE",
            target = "Lnet/minecraft/world/item/ItemStack;isDamageableItem()Z", ordinal = 0), require = 1)
    private boolean essentialcraft5$repairable(boolean original, ItemStack first, ItemStack second) {
        return original && first.isRepairable();
    }

    @WrapOperation(method = "mergeItems", at = @At(value = "INVOKE",
            target = "Lnet/minecraft/world/item/ItemStack;setDamageValue(I)V"), require = 1)
    private void essentialcraft5$keepDamage(ItemStack result, int damage, Operation<Void> original, ItemStack first, ItemStack second) {
        original.call(result, second.isRepairable() ? damage : first.getDamageValue());
    }
}
