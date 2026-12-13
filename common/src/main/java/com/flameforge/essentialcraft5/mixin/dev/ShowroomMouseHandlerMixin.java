package com.flameforge.essentialcraft5.mixin.dev;

import net.minecraft.client.MouseHandler;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/**
 * 展示厅（-PecShowroom）不抓鼠标：它在后台自己跑、机位全靠传送，窗口哪怕只拿到焦点一瞬间，抓鼠标也会把光标锁进窗口。
 * 没开展示厅时不改行为
 */
@Mixin(MouseHandler.class)
public abstract class ShowroomMouseHandlerMixin {

    @Inject(method = "grabMouse", at = @At("HEAD"), cancellable = true)
    private void ec5$showroomNoGrab(CallbackInfo ci) {
        if (Boolean.getBoolean("essentialcraft5.showroom")) {
            ci.cancel();
        }
    }
}
