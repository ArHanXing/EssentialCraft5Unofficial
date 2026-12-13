package com.flameforge.essentialcraft5.mixin.client;

import com.flameforge.essentialcraft5.shim.client.gui.overlay.VanillaGuiOverlay;
import com.flameforge.essentialcraft5.shim.core.wire.client.HudLayers;
import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.llamalad7.mixinextras.injector.wrapoperation.WrapOperation;
import net.minecraft.client.gui.Gui;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.components.BossHealthOverlay;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@Mixin(Gui.class)
public abstract class GuiMixin {
    @Inject(method = "render", at = @At("HEAD"), cancellable = true, require = 1)
    private void ec5$begin(GuiGraphics graphics, float tick, CallbackInfo ci) {
        if (!HudLayers.begin(graphics, tick)) {
            ci.cancel();
        }
    }

    // 没拿望远镜、没结冰时也得画这些层，挂在原版条件分支的出口。
    @Inject(method = "render", require = 0, at = {
            @At(value = "FIELD", target = "Lnet/minecraft/client/gui/Gui;PUMPKIN_BLUR_LOCATION:Lnet/minecraft/resources/ResourceLocation;"),
            @At(value = "INVOKE", target = "Lnet/minecraft/client/player/LocalPlayer;getTicksFrozen()I")
    })
    private void ec5$spyglass(GuiGraphics graphics, float tick, CallbackInfo ci) {
        HudLayers.after(graphics, VanillaGuiOverlay.SPYGLASS);
    }

    @Inject(method = "render", require = 0, at = @At(value = "FIELD",
            target = "Lnet/minecraft/client/player/LocalPlayer;oSpinningEffectIntensity:F"))
    private void ec5$frostbite(GuiGraphics graphics, float tick, CallbackInfo ci) {
        HudLayers.after(graphics, VanillaGuiOverlay.FROSTBITE);
    }

    @Inject(method = "render", require = 0, at = @At(value = "INVOKE", ordinal = 0,
            target = "Lnet/minecraft/client/multiplayer/MultiPlayerGameMode;getPlayerMode()Lnet/minecraft/world/level/GameType;"))
    private void ec5$portal(GuiGraphics graphics, float tick, CallbackInfo ci) {
        HudLayers.after(graphics, VanillaGuiOverlay.PORTAL);
    }

    @Inject(method = "render", require = 0, at = @At(value = "FIELD", ordinal = 1,
            target = "Lnet/minecraft/client/Options;hideGui:Z"))
    private void ec5$hotbar(GuiGraphics graphics, float tick, CallbackInfo ci) {
        HudLayers.after(graphics, VanillaGuiOverlay.HOTBAR);
    }

    @WrapOperation(method = "render", require = 1, at = @At(value = "INVOKE",
            target = "Lnet/minecraft/client/gui/Gui;renderCrosshair(Lnet/minecraft/client/gui/GuiGraphics;)V"))
    private void ec5$crosshair(Gui gui, GuiGraphics graphics, Operation<Void> original) {
        HudLayers.renderVanilla(graphics, VanillaGuiOverlay.CROSSHAIR, () -> original.call(gui, graphics));
    }

    @WrapOperation(method = "render", require = 1, at = @At(value = "INVOKE",
            target = "Lnet/minecraft/client/gui/components/BossHealthOverlay;render(Lnet/minecraft/client/gui/GuiGraphics;)V"))
    private void ec5$bossBars(BossHealthOverlay bars, GuiGraphics graphics, Operation<Void> original) {
        HudLayers.renderVanilla(graphics, VanillaGuiOverlay.BOSS_EVENT_PROGRESS, () -> original.call(bars, graphics));
    }
}
