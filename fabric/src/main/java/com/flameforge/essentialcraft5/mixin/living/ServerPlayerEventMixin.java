package com.flameforge.essentialcraft5.mixin.living;

import com.flameforge.essentialcraft5.shim.core.living.DeathDrops;
import com.flameforge.essentialcraft5.shim.event.entity.living.LivingDeathEvent;
import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.llamalad7.mixinextras.injector.wrapoperation.WrapOperation;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.level.Level;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

import static com.flameforge.essentialcraft5.shim.core.ShimLoading.GAME_BUS;

@Mixin(ServerPlayer.class)
public abstract class ServerPlayerEventMixin {
    @Inject(method = "die", require = 1, cancellable = true, at = @At(value = "INVOKE", shift = At.Shift.AFTER,
            target = "Lnet/minecraft/server/level/ServerPlayer;gameEvent(Lnet/minecraft/world/level/gameevent/GameEvent;)V"))
    private void ec5$serverPlayerDeath(DamageSource source, CallbackInfo callback) {
        if (GAME_BUS.post(new LivingDeathEvent((ServerPlayer) (Object) this, source))) {
            callback.cancel();
        }
    }

    // 背包物品不走 Entity.spawnAtLocation。
    @WrapOperation(method = "drop(Lnet/minecraft/world/item/ItemStack;ZZ)Lnet/minecraft/world/entity/item/ItemEntity;",
            require = 1, at = @At(value = "INVOKE",
            target = "Lnet/minecraft/world/level/Level;addFreshEntity(Lnet/minecraft/world/entity/Entity;)Z"))
    private boolean ec5$captureInventory(Level level, Entity drop, Operation<Boolean> original) {
        return DeathDrops.capture(this, drop) || original.call(level, drop);
    }
}
