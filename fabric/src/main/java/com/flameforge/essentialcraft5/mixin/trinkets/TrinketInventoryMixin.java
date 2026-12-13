package com.flameforge.essentialcraft5.mixin.trinkets;

import com.flameforge.essentialcraft5.shim.core.trinkets.TrinketSeal;
import com.llamalad7.mixinextras.injector.wrapmethod.WrapMethod;
import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import dev.emi.trinkets.api.TrinketInventory;
import net.minecraft.world.entity.LivingEntity;
import org.spongepowered.asm.mixin.Mixin;

@Mixin(TrinketInventory.class)
abstract class TrinketInventoryMixin implements TrinketSeal.InventoryHook {
    @WrapMethod(method = "copyFrom(Lnet/minecraft/world/entity/LivingEntity;Lnet/minecraft/world/entity/LivingEntity;)V", require = 1)
    private static void ec5$copyRealSlots(LivingEntity previous, LivingEntity current, Operation<Void> original) {
        try (var ignored = TrinketSeal.realSlots(previous, current)) {
            original.call(previous, current);
        }
    }
}
