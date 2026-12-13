package com.flameforge.essentialcraft5.mixin.trinkets;

import java.util.Optional;

import com.flameforge.essentialcraft5.shim.core.trinkets.TrinketSeal;
import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.llamalad7.mixinextras.injector.wrapoperation.WrapOperation;
import dev.emi.trinkets.TrinketsMain;
import dev.emi.trinkets.api.TrinketComponent;
import net.minecraft.world.entity.LivingEntity;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;

@Mixin(TrinketsMain.class)
abstract class TrinketsCommandMixin implements TrinketSeal.CommandHook {
    @WrapOperation(method = {"trinketsCommand", "clearCommand"}, require = 2, at = @At(value = "INVOKE",
            target = "Ldev/emi/trinkets/api/TrinketsApi;getTrinketComponent(Lnet/minecraft/world/entity/LivingEntity;)Ljava/util/Optional;"))
    private static Optional<TrinketComponent> ec5$commandSlots(LivingEntity wearer, Operation<Optional<TrinketComponent>> original) {
        try (var ignored = TrinketSeal.realSlots(wearer, null)) {
            return original.call(wearer);
        }
    }
}
