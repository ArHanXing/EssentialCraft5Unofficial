package com.flameforge.essentialcraft5.mixin.trinkets;

import com.flameforge.essentialcraft5.shim.core.trinkets.TrinketGameplay;
import net.minecraft.world.entity.monster.EnderMan;
import net.minecraft.world.entity.player.Player;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

@Mixin(EnderMan.class)
abstract class EnderManMixin {
    @Inject(method = "isLookingAtMe", at = @At("RETURN"), cancellable = true, require = 1)
    private void ec5$anger(Player player, CallbackInfoReturnable<Boolean> result) {
        if (result.getReturnValueZ() && TrinketGameplay.blocksAnger((EnderMan) (Object) this, player)) {
            result.setReturnValue(false);
        }
    }
}
