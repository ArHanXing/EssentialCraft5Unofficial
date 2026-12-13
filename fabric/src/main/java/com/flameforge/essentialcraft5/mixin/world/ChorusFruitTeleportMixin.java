package com.flameforge.essentialcraft5.mixin.world;

import com.flameforge.essentialcraft5.shim.core.ShimLoading;
import com.flameforge.essentialcraft5.shim.event.entity.EntityTeleportEvent;
import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.llamalad7.mixinextras.injector.wrapoperation.WrapOperation;
import com.llamalad7.mixinextras.sugar.Local;
import com.llamalad7.mixinextras.sugar.ref.LocalIntRef;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.item.ChorusFruitItem;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;

@Mixin(ChorusFruitItem.class)
abstract class ChorusFruitTeleportMixin {
    @WrapOperation(method = "finishUsingItem", at = @At(value = "INVOKE",
            target = "Lnet/minecraft/world/entity/LivingEntity;randomTeleport(DDDZ)Z"), require = 1)
    private boolean ec5$teleport(LivingEntity entity, double x, double y, double z, boolean particles,
                                 Operation<Boolean> original, @Local(ordinal = 0) LocalIntRef attempt) {
        var event = new EntityTeleportEvent.ChorusFruit(entity, x, y, z);
        if (ShimLoading.GAME_BUS.post(event).isCanceled()) {
            // 取消时结束原版的 16 次尝试，仍由原版处理食用结果和冷却。
            attempt.set(16);
            return false;
        }
        return original.call(entity, event.getTargetX(), event.getTargetY(), event.getTargetZ(), particles);
    }
}
