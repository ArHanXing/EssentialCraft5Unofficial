package com.flameforge.essentialcraft5.mixin.client;

import com.flameforge.essentialcraft5.shim.client.event.ViewportEvent;
import com.flameforge.essentialcraft5.shim.core.ShimLoading;
import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.llamalad7.mixinextras.injector.wrapoperation.WrapOperation;
import com.llamalad7.mixinextras.sugar.Share;
import com.llamalad7.mixinextras.sugar.ref.LocalFloatRef;
import net.minecraft.client.Camera;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.ModifyArg;

@Mixin(Camera.class)
public abstract class CameraMixin {
    @Unique private float ec5$rollRadians;

    @WrapOperation(method = "setup", require = 1, at = @At(value = "INVOKE", ordinal = 0,
            target = "Lnet/minecraft/client/Camera;setRotation(FF)V"))
    private void ec5$angles(Camera camera, float yaw, float pitch, Operation<Void> original,
                            @Share("roll") LocalFloatRef roll) {
        ViewportEvent.ComputeCameraAngles event = ShimLoading.GAME_BUS.post(
                new ViewportEvent.ComputeCameraAngles(camera, camera.getPartialTickTime(), pitch, 0F));
        roll.set(event.getRoll());
        ec5$rotate(camera, yaw, event.getPitch(), event.getRoll(), original);
    }

    // 正面第三人称把俯仰和滚转一起反向。睡觉时的第三次 setRotation 不带滚转。
    @WrapOperation(method = "setup", require = 1, at = @At(value = "INVOKE", ordinal = 1,
            target = "Lnet/minecraft/client/Camera;setRotation(FF)V"))
    private void ec5$frontView(Camera camera, float yaw, float pitch, Operation<Void> original,
                               @Share("roll") LocalFloatRef roll) {
        ec5$rotate(camera, yaw, pitch, -roll.get(), original);
    }

    @Unique
    private void ec5$rotate(Camera camera, float yaw, float pitch, float roll, Operation<Void> original) {
        float previous = ec5$rollRadians;
        ec5$rollRadians = (float) Math.toRadians(roll);
        try {
            original.call(camera, yaw, pitch);
        } finally {
            ec5$rollRadians = previous;
        }
    }

    // 在原版算前、上、左三个方向之前改四元数，避免画面和摄像机方向不一致。
    @ModifyArg(method = "setRotation", index = 2, require = 1, at = @At(value = "INVOKE",
            target = "Lorg/joml/Quaternionf;rotationYXZ(FFF)Lorg/joml/Quaternionf;"))
    private float ec5$roll(float angle) {
        return angle - ec5$rollRadians;
    }
}
