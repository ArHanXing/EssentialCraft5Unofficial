package com.flameforge.essentialcraft5.mixin.trinkets;

import java.util.Optional;

import com.flameforge.essentialcraft5.shim.core.trinkets.TrinketSeal;
import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.llamalad7.mixinextras.injector.wrapoperation.WrapOperation;
import dev.emi.trinkets.TrinketFeatureRenderer;
import dev.emi.trinkets.api.TrinketComponent;
import net.minecraft.world.entity.LivingEntity;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;

@Mixin(TrinketFeatureRenderer.class)
abstract class TrinketFeatureRendererMixin implements TrinketSeal.RenderHook {
    @WrapOperation(method = "render", require = 1, at = @At(value = "INVOKE",
            target = "Ldev/emi/trinkets/api/TrinketsApi;getTrinketComponent(Lnet/minecraft/world/entity/LivingEntity;)Ljava/util/Optional;"))
    private Optional<TrinketComponent> ec5$wornModels(LivingEntity wearer, Operation<Optional<TrinketComponent>> original) {
        try (var ignored = TrinketSeal.realSlots(wearer, null)) {
            return original.call(wearer);
        }
    }
}
