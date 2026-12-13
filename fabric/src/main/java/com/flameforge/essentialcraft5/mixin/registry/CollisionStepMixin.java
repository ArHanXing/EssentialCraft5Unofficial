package com.flameforge.essentialcraft5.mixin.registry;

import com.flameforge.essentialcraft5.shim.common.extensions.IForgeEntity;
import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.llamalad7.mixinextras.injector.wrapoperation.WrapOperation;
import net.minecraft.world.entity.Entity;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;

@Mixin(Entity.class)
abstract class CollisionStepMixin {
    @WrapOperation(method = {"collide"}, at = @At(value = "INVOKE",
            target = "Lnet/minecraft/world/entity/Entity;maxUpStep()F"), require = 4)
    private float ec5$step(Entity entity, Operation<Float> original) {
        return IForgeEntity.adjustedStep(entity, original.call(entity));
    }
}
