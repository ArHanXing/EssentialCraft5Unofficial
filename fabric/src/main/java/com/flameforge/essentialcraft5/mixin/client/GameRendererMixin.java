package com.flameforge.essentialcraft5.mixin.client;

import com.flameforge.essentialcraft5.shim.client.event.ViewportEvent;
import com.flameforge.essentialcraft5.shim.core.ShimLoading;
import com.llamalad7.mixinextras.injector.ModifyReturnValue;
import net.minecraft.client.Camera;
import net.minecraft.client.renderer.GameRenderer;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;

@Mixin(GameRenderer.class)
public abstract class GameRendererMixin {
    @ModifyReturnValue(method = "getFov", at = @At("TAIL"), require = 1)
    private double ec5$fov(double original, Camera camera, float tick, boolean configured) {
        ViewportEvent.ComputeFov event = new ViewportEvent.ComputeFov(camera, tick, original, configured);
        ShimLoading.GAME_BUS.post(event);
        return event.getFOV();
    }
}
