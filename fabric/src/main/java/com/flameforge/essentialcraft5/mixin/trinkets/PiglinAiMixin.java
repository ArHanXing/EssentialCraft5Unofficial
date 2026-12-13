package com.flameforge.essentialcraft5.mixin.trinkets;

import com.flameforge.essentialcraft5.shim.core.trinkets.TrinketGameplay;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.monster.piglin.PiglinAi;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

@Mixin(PiglinAi.class)
abstract class PiglinAiMixin {
    @Inject(method = "isWearingGold", at = @At("RETURN"), cancellable = true, require = 1)
    private static void ec5$neutralTrinket(LivingEntity wearer, CallbackInfoReturnable<Boolean> result) {
        if (!result.getReturnValueZ() && TrinketGameplay.neutralToPiglins(wearer)) {
            result.setReturnValue(true);
        }
    }
}
