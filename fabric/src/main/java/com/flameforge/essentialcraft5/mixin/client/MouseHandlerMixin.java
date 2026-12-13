package com.flameforge.essentialcraft5.mixin.client;

import com.flameforge.essentialcraft5.shim.client.ClientHooks;
import com.flameforge.essentialcraft5.shim.client.event.InputEvent;
import com.flameforge.essentialcraft5.shim.core.ShimLoading;
import com.llamalad7.mixinextras.sugar.Local;
import net.minecraft.client.MouseHandler;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@Mixin(MouseHandler.class)
public abstract class MouseHandlerMixin {
    @Inject(method = "onPress", require = 1, cancellable = true, at = @At(value = "FIELD", ordinal = 0,
            target = "Lnet/minecraft/client/Minecraft;screen:Lnet/minecraft/client/gui/screens/Screen;"))
    private void ec5$button(long window, int button, int action, int modifiers, CallbackInfo ci) {
        if (ShimLoading.GAME_BUS.post(new InputEvent.MouseButton.Pre(button, action)).isCanceled()) {
            ci.cancel();
        }
    }

    // 原版已扣除整格滚动量，再拦快捷栏切换。槽 10、12 是乘过灵敏度的横向、纵向滚动量。
    @Inject(method = "onScroll", require = 1, cancellable = true, at = @At(value = "INVOKE",
            target = "Lnet/minecraft/client/player/LocalPlayer;isSpectator()Z"))
    private void ec5$scroll(long window, double horizontal, double vertical, CallbackInfo ci,
                            @Local(index = 10) double deltaX, @Local(index = 12) double deltaY) {
        if (ClientHooks.onMouseScroll((MouseHandler) (Object) this, deltaX, deltaY)) {
            ci.cancel();
        }
    }
}
