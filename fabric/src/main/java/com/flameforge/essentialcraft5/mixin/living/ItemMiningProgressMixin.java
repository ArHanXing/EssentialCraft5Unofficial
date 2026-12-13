package com.flameforge.essentialcraft5.mixin.living;

import com.flameforge.essentialcraft5.shim.core.item.ItemHooks;
import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.llamalad7.mixinextras.injector.wrapoperation.WrapOperation;
import net.minecraft.client.multiplayer.MultiPlayerGameMode;
import net.minecraft.world.item.ItemStack;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;

@Mixin(MultiPlayerGameMode.class)
abstract class ItemMiningProgressMixin {
    @WrapOperation(method = "sameDestroyTarget", at = @At(value = "INVOKE",
            target = "Lnet/minecraft/world/item/ItemStack;isSameItemSameComponents(Lnet/minecraft/world/item/ItemStack;Lnet/minecraft/world/item/ItemStack;)Z"), require = 1)
    private boolean ec5$continueMining(ItemStack held, ItemStack started, Operation<Boolean> original) {
        return ItemHooks.local(started) ? !started.shouldCauseBlockBreakReset(held) : original.call(held, started);
    }
}
