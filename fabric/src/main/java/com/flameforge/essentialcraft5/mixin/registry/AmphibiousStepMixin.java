package com.flameforge.essentialcraft5.mixin.registry;

import com.flameforge.essentialcraft5.shim.common.extensions.IForgeEntity;
import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.llamalad7.mixinextras.injector.wrapoperation.WrapOperation;
import net.minecraft.world.level.pathfinder.AmphibiousNodeEvaluator;
import net.minecraft.world.entity.Mob;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;

@Mixin(AmphibiousNodeEvaluator.class)
abstract class AmphibiousStepMixin {
    @WrapOperation(method = {"getNeighbors"}, at = @At(value = "INVOKE",
            target = "Lnet/minecraft/world/entity/Mob;maxUpStep()F"), require = 1)
    private float ec5$step(Mob entity, Operation<Float> original) {
        return IForgeEntity.adjustedStep(entity, original.call(entity));
    }
}
