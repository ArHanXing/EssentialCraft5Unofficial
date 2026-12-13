package com.flameforge.essentialcraft5.mixin.world;

import com.flameforge.essentialcraft5.shim.core.ShimLoading;
import com.flameforge.essentialcraft5.shim.event.entity.player.AdvancementEvent.AdvancementProgressEvent;
import com.flameforge.essentialcraft5.shim.event.entity.player.AdvancementEvent.AdvancementProgressEvent.ProgressType;
import net.minecraft.advancements.AdvancementHolder;
import net.minecraft.advancements.AdvancementProgress;
import net.minecraft.server.PlayerAdvancements;
import net.minecraft.server.level.ServerPlayer;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

@Mixin(PlayerAdvancements.class)
abstract class AdvancementMixin {
    @Shadow private ServerPlayer player;
    @Shadow public abstract AdvancementProgress getOrStartProgress(AdvancementHolder advancement);

    @Inject(method = "award", at = @At(value = "INVOKE",
            target = "Lnet/minecraft/server/PlayerAdvancements;unregisterListeners(Lnet/minecraft/advancements/AdvancementHolder;)V"), require = 1)
    private void ec5$grant(AdvancementHolder advancement, String criterion, CallbackInfoReturnable<Boolean> cir) {
        ShimLoading.GAME_BUS.post(new AdvancementProgressEvent(player, advancement, getOrStartProgress(advancement),
                criterion, ProgressType.GRANT));
    }

    @Inject(method = "revoke", at = @At(value = "INVOKE",
            target = "Lnet/minecraft/server/PlayerAdvancements;registerListeners(Lnet/minecraft/advancements/AdvancementHolder;)V"), require = 1)
    private void ec5$revoke(AdvancementHolder advancement, String criterion, CallbackInfoReturnable<Boolean> cir) {
        ShimLoading.GAME_BUS.post(new AdvancementProgressEvent(player, advancement, getOrStartProgress(advancement),
                criterion, ProgressType.REVOKE));
    }
}
