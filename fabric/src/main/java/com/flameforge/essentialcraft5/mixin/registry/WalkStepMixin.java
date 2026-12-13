package com.flameforge.essentialcraft5.mixin.registry;

import com.flameforge.essentialcraft5.shim.common.extensions.IForgeEntity;
import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.llamalad7.mixinextras.injector.wrapoperation.WrapOperation;
import net.minecraft.world.level.pathfinder.WalkNodeEvaluator;
import net.minecraft.world.entity.Mob;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;

@Mixin(WalkNodeEvaluator.class)
abstract class WalkStepMixin {
    @WrapOperation(method = {"getNeighbors", "getMobJumpHeight"}, at = @At(value = "INVOKE",
            target = "Lnet/minecraft/world/entity/Mob;maxUpStep()F"), require = 2)
    private float ec5$step(Mob entity, Operation<Float> original) {
        return IForgeEntity.adjustedStep(entity, original.call(entity));
    }
}
