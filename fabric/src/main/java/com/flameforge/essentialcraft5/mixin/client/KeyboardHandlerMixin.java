package com.flameforge.essentialcraft5.mixin.client;

import com.flameforge.essentialcraft5.shim.client.event.InputEvent;
import com.flameforge.essentialcraft5.shim.client.event.ScreenEvent;
import com.flameforge.essentialcraft5.shim.core.ShimLoading;
import com.llamalad7.mixinextras.sugar.Local;
import net.minecraft.client.KeyboardHandler;
import net.minecraft.client.gui.screens.Screen;
import org.lwjgl.glfw.GLFW;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@Mixin(KeyboardHandler.class)
public abstract class KeyboardHandlerMixin {
    // 先让输入框处理，未消费的键才能触发手册。这个数组是原版从回调带回的处理结果。
    @Inject(method = "keyPress", require = 1, at = @At(value = "INVOKE", shift = At.Shift.AFTER,
            target = "Lnet/minecraft/client/gui/screens/Screen;wrapScreenError(Ljava/lang/Runnable;Ljava/lang/String;Ljava/lang/String;)V"))
    private void ec5$screenKey(long window, int key, int scanCode, int action, int modifiers, CallbackInfo ci,
                               @Local Screen screen, @Local boolean[] handled) {
        if (!handled[0] && (action == GLFW.GLFW_PRESS || action == GLFW.GLFW_REPEAT)) {
            handled[0] = ShimLoading.GAME_BUS.post(new ScreenEvent.KeyPressed.Post(screen, key, scanCode)).isCanceled();
        }
    }

    @Inject(method = "keyPress", at = @At("TAIL"), require = 1)
    private void ec5$key(long window, int key, int scanCode, int action, int modifiers, CallbackInfo ci) {
        ShimLoading.GAME_BUS.post(new InputEvent.Key(key, scanCode, action));
    }
}
