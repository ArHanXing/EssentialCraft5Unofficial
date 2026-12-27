package com.flameforge.essentialcraft5.mixin.client;

import com.flameforge.essentialcraft5.shim.client.event.InputEvent;
import com.flameforge.essentialcraft5.shim.client.event.ScreenEvent;
import com.flameforge.essentialcraft5.shim.core.ShimLoading;
import com.flameforge.essentialcraft5.shim.core.wire.ClientPlayerEvents;
import com.llamalad7.mixinextras.injector.v2.WrapWithCondition;
import com.llamalad7.mixinextras.sugar.Local;
import com.llamalad7.mixinextras.sugar.Share;
import com.llamalad7.mixinextras.sugar.ref.LocalBooleanRef;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.client.player.LocalPlayer;
import net.minecraft.world.InteractionHand;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

@Mixin(Minecraft.class)
public abstract class MinecraftMixin {
    @Shadow public LocalPlayer player;

    // Fabric 的换世界事件跳过 null。这里与渲染同步，避免在 Netty 断线回调中释放资源或把清理拖到下次登录。
    @Inject(method = "updateLevelInEngines", at = @At("HEAD"), require = 1)
    private void ec5$levelCleared(ClientLevel level, CallbackInfo ci) {
        if (level == null) {
            ClientPlayerEvents.onLevelCleared();
        }
    }

    @Inject(method = "setScreen", at = @At("HEAD"), cancellable = true, require = 1)
    private void ec5$opening(Screen screen, CallbackInfo ci) {
        if (screen != null && ShimLoading.GAME_BUS.post(new ScreenEvent.Opening(screen)).isCanceled()) {
            ci.cancel();
        }
    }

    // 逐手判断。主手已经处理了右击时，副手的魔杖不应额外开工。
    @Inject(method = "startUseItem", require = 1, cancellable = true, at = @At(value = "INVOKE",
            target = "Lnet/minecraft/client/player/LocalPlayer;getItemInHand(Lnet/minecraft/world/InteractionHand;)Lnet/minecraft/world/item/ItemStack;"))
    private void ec5$use(CallbackInfo ci, @Local InteractionHand hand, @Share("noSwing") LocalBooleanRef noSwing) {
        if (ec5$cancelInput(1, hand, noSwing)) {
            ci.cancel();
        }
    }

    @Inject(method = "startAttack", require = 1, cancellable = true, at = @At(value = "INVOKE",
            target = "Lnet/minecraft/client/player/LocalPlayer;getItemInHand(Lnet/minecraft/world/InteractionHand;)Lnet/minecraft/world/item/ItemStack;"))
    private void ec5$attack(CallbackInfoReturnable<Boolean> cir, @Share("noSwing") LocalBooleanRef noSwing) {
        if (ec5$cancelInput(0, InteractionHand.MAIN_HAND, noSwing)) {
            cir.setReturnValue(false);
        }
    }

    @Unique
    private boolean ec5$cancelInput(int button, InteractionHand hand, LocalBooleanRef noSwing) {
        InputEvent.InteractionKeyMappingTriggered event = new InputEvent.InteractionKeyMappingTriggered(button, hand);
        boolean cancel = ShimLoading.GAME_BUS.post(event).isCanceled();
        noSwing.set(!event.shouldSwingHand());
        if (cancel && event.shouldSwingHand()) {
            player.swing(hand);
        }
        return cancel;
    }

    @WrapWithCondition(method = {"startAttack", "startUseItem"}, require = 1, at = @At(value = "INVOKE",
            target = "Lnet/minecraft/client/player/LocalPlayer;swing(Lnet/minecraft/world/InteractionHand;)V"))
    private boolean ec5$swing(LocalPlayer player, InteractionHand hand, @Share("noSwing") LocalBooleanRef noSwing) {
        return !noSwing.get();
    }
}
