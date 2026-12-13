package com.flameforge.essentialcraft5.mixin.living;

import com.flameforge.essentialcraft5.shim.core.living.EntityTicks;
import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.llamalad7.mixinextras.injector.wrapoperation.WrapOperation;
import net.minecraft.world.entity.Entity;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;

@Mixin(Entity.class)
public abstract class PassengerTickMixin {
    // 取消乘客的 tick 也得清速度、跟着坐骑移动。
    @WrapOperation(method = "rideTick", require = 1, at = @At(value = "INVOKE",
            target = "Lnet/minecraft/world/entity/Entity;tick()V"))
    private void ec5$tickPassenger(Entity entity, Operation<Void> original) {
        EntityTicks.tick(entity, original);
    }
}
