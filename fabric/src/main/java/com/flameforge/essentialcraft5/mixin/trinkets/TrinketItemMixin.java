package com.flameforge.essentialcraft5.mixin.trinkets;

import com.flameforge.essentialcraft5.shim.core.trinkets.TrinketSeal;
import dev.emi.trinkets.api.TrinketItem;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.item.ItemStack;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

@Mixin(TrinketItem.class)
abstract class TrinketItemMixin implements TrinketSeal.ItemHook {
    @Inject(method = "equipItem(Lnet/minecraft/world/entity/LivingEntity;Lnet/minecraft/world/item/ItemStack;)Z",
            at = @At("HEAD"), cancellable = true, require = 1)
    private static void ec5$lockUse(LivingEntity wearer, ItemStack stack, CallbackInfoReturnable<Boolean> callback) {
        if (TrinketSeal.isSealed(wearer)) {
            callback.setReturnValue(false);
        }
    }
}
