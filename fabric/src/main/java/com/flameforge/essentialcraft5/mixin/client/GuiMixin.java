package com.flameforge.essentialcraft5.mixin.client;

import com.flameforge.essentialcraft5.shim.client.gui.VanillaGuiLayers;
import com.flameforge.essentialcraft5.shim.core.wire.client.HudLayers;
import net.minecraft.client.DeltaTracker;
import net.minecraft.client.gui.Gui;
import net.minecraft.client.gui.GuiGraphics;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@Mixin(Gui.class)
public abstract class GuiMixin {
    @Inject(method = "render", at = @At("HEAD"), cancellable = true, require = 1)
    private void ec5$begin(GuiGraphics graphics, DeltaTracker tick, CallbackInfo ci) {
        if (!HudLayers.begin(graphics, tick)) {
            ci.cancel();
        }
    }

    @Inject(method = "renderCameraOverlays", at = @At("TAIL"), require = 0)
    private void ec5$camera(GuiGraphics graphics, DeltaTracker tick, CallbackInfo ci) {
        HudLayers.after(graphics, VanillaGuiLayers.CAMERA_OVERLAYS);
    }

    @Inject(method = "renderCrosshair", at = @At("HEAD"), cancellable = true, require = 1)
    private void ec5$crosshairPre(GuiGraphics graphics, DeltaTracker tick, CallbackInfo ci) {
        if (HudLayers.cancelVanilla(graphics, VanillaGuiLayers.CROSSHAIR)) {
            ci.cancel();
        }
    }

    @Inject(method = "renderCrosshair", at = @At("RETURN"), require = 0)
    private void ec5$crosshairPost(GuiGraphics graphics, DeltaTracker tick, CallbackInfo ci) {
        HudLayers.endVanilla(graphics, VanillaGuiLayers.CROSSHAIR);
    }

    @Inject(method = "renderHotbarAndDecorations", at = @At("TAIL"), require = 0)
    private void ec5$hotbar(GuiGraphics graphics, DeltaTracker tick, CallbackInfo ci) {
        HudLayers.after(graphics, VanillaGuiLayers.HOTBAR);
    }
}
