package com.flameforge.essentialcraft5.mixin.client;

import com.flameforge.essentialcraft5.shim.client.event.ViewportEvent;
import com.flameforge.essentialcraft5.shim.core.ShimLoading;
import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.llamalad7.mixinextras.injector.wrapoperation.WrapOperation;
import com.mojang.blaze3d.systems.RenderSystem;
import net.minecraft.client.Camera;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.client.renderer.FogRenderer;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@Mixin(FogRenderer.class)
public abstract class FogRendererMixin {
    @Shadow private static float fogRed;
    @Shadow private static float fogGreen;
    @Shadow private static float fogBlue;

    // 第一次清屏只在细雪里走。末尾这次才是最终雾色，后续的着色器还会读静态字段。
    @WrapOperation(method = "setupColor", require = 1, at = @At(value = "INVOKE",
            target = "Lcom/mojang/blaze3d/systems/RenderSystem;clearColor(FFFF)V", ordinal = 1))
    private static void ec5$fogColor(float red, float green, float blue, float alpha, Operation<Void> original,
                                    Camera camera, float tick, ClientLevel level, int distance, float darken) {
        ViewportEvent.ComputeFogColor event = new ViewportEvent.ComputeFogColor(camera, tick, red, green, blue);
        ShimLoading.GAME_BUS.post(event);
        fogRed = event.getRed();
        fogGreen = event.getGreen();
        fogBlue = event.getBlue();
        original.call(fogRed, fogGreen, fogBlue, alpha);
    }

    @Inject(method = "setupFog", at = @At("TAIL"), require = 1)
    private static void ec5$fogDistance(Camera camera, FogRenderer.FogMode mode, float distance, boolean thick,
                                       float tick, CallbackInfo ci) {
        ViewportEvent.RenderFog event = new ViewportEvent.RenderFog(mode, camera.getFluidInCamera(), camera, tick,
                RenderSystem.getShaderFogStart(), RenderSystem.getShaderFogEnd());
        if (ShimLoading.GAME_BUS.post(event).isCanceled()) {
            RenderSystem.setShaderFogStart(event.getNearPlaneDistance());
            RenderSystem.setShaderFogEnd(event.getFarPlaneDistance());
        }
    }
}
