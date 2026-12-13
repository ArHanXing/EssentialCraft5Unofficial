package com.flameforge.essentialcraft5.mixin.trinkets;

import java.util.Optional;

import com.flameforge.essentialcraft5.shim.core.trinkets.TrinketSeal;
import dev.emi.trinkets.api.TrinketComponent;
import dev.emi.trinkets.api.TrinketsApi;
import net.minecraft.world.entity.LivingEntity;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

@Mixin(TrinketsApi.class)
abstract class TrinketsApiMixin implements TrinketSeal.ApiHook {
    @Inject(method = "getTrinketComponent", at = @At("RETURN"), cancellable = true, require = 1)
    private static void ec5$masked(LivingEntity entity, CallbackInfoReturnable<Optional<TrinketComponent>> callback) {
        if (TrinketSeal.isSealed(entity) && !TrinketSeal.seesReal(entity)) {
            callback.setReturnValue(callback.getReturnValue().map(TrinketSeal::masked));
        }
    }
}
