package com.flameforge.essentialcraft5.mixin.client;

import com.flameforge.essentialcraft5.shim.client.event.ViewportEvent;
import com.flameforge.essentialcraft5.shim.core.ShimLoading;
import com.llamalad7.mixinextras.injector.ModifyReturnValue;
import com.llamalad7.mixinextras.sugar.Local;
import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.math.Axis;
import net.minecraft.client.Camera;
import net.minecraft.client.renderer.GameRenderer;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@Mixin(GameRenderer.class)
public abstract class GameRendererMixin {
    @ModifyReturnValue(method = "getFov", at = @At("TAIL"), require = 1)
    private double ec5$fov(double original, Camera camera, float tick, boolean configured) {
        ViewportEvent.ComputeFov event = new ViewportEvent.ComputeFov(camera, tick, original, configured);
        ShimLoading.GAME_BUS.post(event);
        return event.getFOV();
    }

    @Inject(method = "renderLevel", require = 1, at = @At(value = "INVOKE",
            target = "Lnet/minecraft/client/Camera;setup(Lnet/minecraft/world/level/BlockGetter;Lnet/minecraft/world/entity/Entity;ZZF)V",
            shift = At.Shift.AFTER))
    private void ec5$angles(float tick, long finishTime, PoseStack pose, CallbackInfo ci, @Local Camera camera) {
        float pitch = camera.getXRot();
        ViewportEvent.ComputeCameraAngles event = new ViewportEvent.ComputeCameraAngles(camera, tick, pitch, 0F);
        ShimLoading.GAME_BUS.post(event);
        if (event.getPitch() != pitch) {
            ((CameraAccessor) camera).ec5$setRotation(camera.getYRot(), event.getPitch());
        }
        if (event.getRoll() != 0F) {
            pose.mulPose(Axis.ZP.rotationDegrees(event.getRoll()));
        }
    }
}
