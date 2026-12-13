package com.flameforge.essentialcraft5.mixin.world;

import com.flameforge.essentialcraft5.shim.core.ShimLoading;
import com.flameforge.essentialcraft5.shim.event.entity.player.PlayerXpEvent;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.ExperienceOrb;
import net.minecraft.world.entity.player.Player;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@Mixin(ExperienceOrb.class)
abstract class ExperienceOrbMixin {
    @Inject(method = "playerTouch", at = @At("HEAD"), cancellable = true, require = 1)
    private void essentialcraft5$pickup(Player player, CallbackInfo ci) {
        ExperienceOrb orb = (ExperienceOrb) (Object) this;
        if (player instanceof ServerPlayer && player.takeXpDelay == 0
                && ShimLoading.GAME_BUS.post(new PlayerXpEvent.PickupXp(player, orb)).isCanceled()) {
            ci.cancel();
        }
    }
}
