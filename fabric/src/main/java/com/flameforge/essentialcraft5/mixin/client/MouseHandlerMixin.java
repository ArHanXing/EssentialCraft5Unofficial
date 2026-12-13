package com.flameforge.essentialcraft5.mixin.client;

import com.flameforge.essentialcraft5.shim.client.ForgeHooksClient;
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
        if (ShimLoading.GAME_BUS.post(new InputEvent.MouseButton.Pre(button, action))) {
            ci.cancel();
        }
    }

    // 原版已扣除整格滚动量，再拦快捷栏切换。槽 7 是乘过滚轮灵敏度的值。
    @Inject(method = "onScroll", require = 1, cancellable = true, at = @At(value = "INVOKE",
            target = "Lnet/minecraft/client/player/LocalPlayer;isSpectator()Z"))
    private void ec5$scroll(long window, double horizontal, double vertical, CallbackInfo ci, @Local(index = 7) double delta) {
        if (ForgeHooksClient.onMouseScroll((MouseHandler) (Object) this, delta)) {
            ci.cancel();
        }
    }
}
