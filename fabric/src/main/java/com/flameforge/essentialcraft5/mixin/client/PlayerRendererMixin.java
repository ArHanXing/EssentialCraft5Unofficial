package com.flameforge.essentialcraft5.mixin.client;

import com.flameforge.essentialcraft5.shim.client.event.RenderPlayerEvent;
import com.flameforge.essentialcraft5.shim.core.ShimLoading;
import com.mojang.blaze3d.vertex.PoseStack;
import net.minecraft.client.player.AbstractClientPlayer;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.entity.player.PlayerRenderer;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@Mixin(PlayerRenderer.class)
public abstract class PlayerRendererMixin {
    // 只挂具体重载。两个桥接方法也会走到这里，重复发会把飞板画两遍。
    @Inject(method = "render(Lnet/minecraft/client/player/AbstractClientPlayer;FFLcom/mojang/blaze3d/vertex/PoseStack;Lnet/minecraft/client/renderer/MultiBufferSource;I)V",
            at = @At("TAIL"), require = 1)
    private void ec5$renderPlayer(AbstractClientPlayer player, float yaw, float tick, PoseStack pose,
                                  MultiBufferSource buffers, int light, CallbackInfo ci) {
        ShimLoading.GAME_BUS.post(new RenderPlayerEvent.Post(player, tick, pose, buffers, light));
    }
}
