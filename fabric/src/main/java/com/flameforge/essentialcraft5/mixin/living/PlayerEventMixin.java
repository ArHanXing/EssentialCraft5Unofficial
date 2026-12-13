package com.flameforge.essentialcraft5.mixin.living;

import com.flameforge.essentialcraft5.shim.core.living.BreakSpeedContext;
import com.flameforge.essentialcraft5.shim.event.TickEvent;
import com.flameforge.essentialcraft5.shim.event.entity.living.LivingDeathEvent;
import com.llamalad7.mixinextras.injector.ModifyReturnValue;
import com.llamalad7.mixinextras.injector.v2.WrapWithCondition;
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
        GAME_BUS.post(new TickEvent.PlayerTickEvent(TickEvent.Phase.START, (Player) (Object) this));
    }

    @Inject(method = "tick", at = @At("TAIL"), require = 1)
    private void ec5$afterPlayerTick(CallbackInfo callback) {
        GAME_BUS.post(new TickEvent.PlayerTickEvent(TickEvent.Phase.END, (Player) (Object) this));
    }

    @ModifyReturnValue(method = "getDestroySpeed", at = @At("RETURN"), require = 1)
    private float ec5$breakSpeed(float speed, BlockState state) {
        return BreakSpeedContext.adjust((Player) (Object) this, state, speed);
    }

    @Inject(method = "die", at = @At("HEAD"), cancellable = true, require = 1)
    private void ec5$playerDeath(DamageSource source, CallbackInfo callback) {
        if (GAME_BUS.post(new LivingDeathEvent((Player) (Object) this, source))) {
            callback.cancel();
        }
    }

    // 服务端的非联机玩家在父类里已经掉过一次。ServerPlayer 自己实现了 die。
    @WrapWithCondition(method = "die", require = 1, at = @At(value = "INVOKE",
            target = "Lnet/minecraft/world/entity/player/Player;dropAllDeathLoot(Lnet/minecraft/world/damagesource/DamageSource;)V"))
    private boolean ec5$dropOnce(Player player, DamageSource source) {
        return player.level().isClientSide;
    }
}
