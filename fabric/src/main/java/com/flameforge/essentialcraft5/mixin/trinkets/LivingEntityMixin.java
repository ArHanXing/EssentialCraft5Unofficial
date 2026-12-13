package com.flameforge.essentialcraft5.mixin.trinkets;

import com.flameforge.essentialcraft5.shim.core.trinkets.TrinketSeal;
import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.llamalad7.mixinextras.injector.wrapoperation.WrapOperation;
import net.minecraft.world.entity.LivingEntity;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;

@Mixin(LivingEntity.class)
abstract class LivingEntityMixin implements TrinketSeal.DeathHook {
    @WrapOperation(method = "dropAllDeathLoot", require = 1, at = @At(value = "INVOKE",
            target = "Lnet/minecraft/world/entity/LivingEntity;dropEquipment()V"))
    private void ec5$dropRealTrinkets(LivingEntity wearer, Operation<Void> original) {
        try (var ignored = TrinketSeal.realSlots(wearer, null)) {
            original.call(wearer);
        }
    }
}
