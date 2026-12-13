package com.flameforge.essentialcraft5.mixin.world;

import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.llamalad7.mixinextras.injector.wrapoperation.WrapOperation;
import net.minecraft.world.Container;
import net.minecraft.world.inventory.GrindstoneMenu;
import net.minecraft.world.item.ItemStack;
import org.spongepowered.asm.mixin.Final;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.ModifyArg;

@Mixin(GrindstoneMenu.class)
abstract class GrindstoneMenuMixin {
    @Shadow @Final private Container repairSlots;

    @WrapOperation(method = "createResult", at = @At(value = "INVOKE",
            target = "Lnet/minecraft/world/item/ItemStack;isDamageableItem()Z"), require = 1)
    private boolean essentialcraft5$repairable(ItemStack stack, Operation<Boolean> original) {
        return original.call(stack) && stack.getItem().isRepairable(stack);
    }

    // 不可修理的两件只有完全相同才会叠成两件，砂轮输出也不能超过堆叠上限。
    @WrapOperation(method = "createResult", at = @At(value = "INVOKE",
            target = "Lnet/minecraft/world/item/ItemStack;matches(Lnet/minecraft/world/item/ItemStack;Lnet/minecraft/world/item/ItemStack;)Z"), require = 1)
    private boolean essentialcraft5$stackablePair(ItemStack first, ItemStack second, Operation<Boolean> original) {
        return first.getMaxStackSize() >= 2 && original.call(first, second);
    }

    @ModifyArg(method = "createResult", at = @At(value = "INVOKE",
            target = "Lnet/minecraft/world/inventory/GrindstoneMenu;removeNonCurses(Lnet/minecraft/world/item/ItemStack;II)Lnet/minecraft/world/item/ItemStack;"),
            index = 1, require = 1)
    private int essentialcraft5$keepDamage(int original) {
        ItemStack first = repairSlots.getItem(0);
        if (!first.isEmpty() && !repairSlots.getItem(1).isEmpty() && !first.getItem().isRepairable(first)) {
            return first.getDamageValue();
        }
        return original;
    }
}
