package com.flameforge.essentialcraft5.mixin.living;

import com.flameforge.essentialcraft5.shim.core.living.BreakSpeedContext;
import com.flameforge.essentialcraft5.shim.event.tick.PlayerTickEvent;
import com.flameforge.essentialcraft5.shim.event.entity.living.LivingDeathEvent;
import com.llamalad7.mixinextras.injector.ModifyReturnValue;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.level.block.state.BlockState;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

import static com.flameforge.essentialcraft5.shim.core.ShimLoading.GAME_BUS;

@Mixin(Player.class)
public abstract class PlayerEventMixin {
    @Inject(method = "tick", at = @At("HEAD"), require = 1)
    private void ec5$beforePlayerTick(CallbackInfo callback) {
        GAME_BUS.post(new PlayerTickEvent.Pre((Player) (Object) this));
    }

    @Inject(method = "tick", at = @At("TAIL"), require = 1)
    private void ec5$afterPlayerTick(CallbackInfo callback) {
        GAME_BUS.post(new PlayerTickEvent.Post((Player) (Object) this));
    }

    @ModifyReturnValue(method = "getDestroySpeed", at = @At("RETURN"), require = 1)
    private float ec5$breakSpeed(float speed, BlockState state) {
        return BreakSpeedContext.adjust((Player) (Object) this, state, speed);
    }

    @Inject(method = "die", at = @At("HEAD"), cancellable = true, require = 1)
    private void ec5$playerDeath(DamageSource source, CallbackInfo callback) {
        if (GAME_BUS.post(new LivingDeathEvent((Player) (Object) this, source)).isCanceled()) {
            callback.cancel();
        }
    }
}
