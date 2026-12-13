package com.flameforge.essentialcraft5.mixin.world;

import com.flameforge.essentialcraft5.shim.event.entity.player.PlayerInteractEvent;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.player.Player;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

import static com.flameforge.essentialcraft5.shim.core.ShimLoading.GAME_BUS;

@Mixin(Player.class)
abstract class AnimalInteractMixin {
    // 包入口先交给 Fabric 的保护回调，直接调用和经网络到达的交互都在实体自行处理前发一次。
    @Inject(method = "interactOn", at = @At(value = "INVOKE",
            target = "Lnet/minecraft/world/entity/Entity;interact(Lnet/minecraft/world/entity/player/Player;Lnet/minecraft/world/InteractionHand;)Lnet/minecraft/world/InteractionResult;"),
            cancellable = true, require = 1)
    private void essentialcraft5$interact(Entity target, InteractionHand hand, CallbackInfoReturnable<InteractionResult> result) {
        var event = new PlayerInteractEvent.EntityInteract((Player) (Object) this, hand, target);
        GAME_BUS.post(event);
        if (event.isCanceled()) {
            result.setReturnValue(event.getCancellationResult());
        }
    }
}
