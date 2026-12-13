package com.flameforge.essentialcraft5.mixin.client;

import com.flameforge.essentialcraft5.shim.client.event.CustomizeGuiOverlayEvent;
import com.flameforge.essentialcraft5.shim.client.gui.VanillaGuiLayers;
import com.flameforge.essentialcraft5.shim.core.ShimLoading;
import com.flameforge.essentialcraft5.shim.core.wire.client.HudLayers;
import com.llamalad7.mixinextras.injector.v2.WrapWithCondition;
import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.llamalad7.mixinextras.injector.wrapoperation.WrapOperation;
import com.llamalad7.mixinextras.sugar.Share;
import com.llamalad7.mixinextras.sugar.ref.LocalBooleanRef;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.Font;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.components.BossHealthOverlay;
import net.minecraft.network.chat.Component;
import net.minecraft.world.BossEvent;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@Mixin(BossHealthOverlay.class)
public abstract class BossHealthOverlayMixin {
    @Inject(method = "render", at = @At("HEAD"), cancellable = true, require = 1)
    private void ec5$bossPre(GuiGraphics graphics, CallbackInfo ci) {
        if (HudLayers.cancelVanilla(graphics, VanillaGuiLayers.BOSS_OVERLAY)) {
            ci.cancel();
        }
    }

    @Inject(method = "render", at = @At("RETURN"), require = 1)
    private void ec5$bossPost(GuiGraphics graphics, CallbackInfo ci) {
        HudLayers.endVanilla(graphics, VanillaGuiLayers.BOSS_OVERLAY);
    }

    @WrapWithCondition(method = "render", require = 1, at = @At(value = "INVOKE",
            target = "Lnet/minecraft/client/gui/components/BossHealthOverlay;drawBar(Lnet/minecraft/client/gui/GuiGraphics;IILnet/minecraft/world/BossEvent;)V"))
    private boolean ec5$bar(BossHealthOverlay bars, GuiGraphics graphics, int x, int y, BossEvent boss,
                            @Share("hidden") LocalBooleanRef hidden) {
        int increment = 10 + Minecraft.getInstance().font.lineHeight;
        hidden.set(ShimLoading.GAME_BUS.post(new CustomizeGuiOverlayEvent.BossEventProgress(y, increment)).isCanceled());
        return !hidden.get();
    }

    @WrapOperation(method = "render", require = 1, at = @At(value = "INVOKE",
            target = "Lnet/minecraft/client/gui/GuiGraphics;drawString(Lnet/minecraft/client/gui/Font;Lnet/minecraft/network/chat/Component;III)I"))
    private int ec5$name(GuiGraphics graphics, Font font, Component name, int x, int y, int color, Operation<Integer> original,
                          @Share("hidden") LocalBooleanRef hidden) {
        return hidden.get() ? 0 : original.call(graphics, font, name, x, y, color);
    }
}
