package com.flameforge.essentialcraft5.mixin.world;

import com.flameforge.essentialcraft5.shim.event.ForgeEventFactory;
import com.flameforge.essentialcraft5.shim.event.entity.EntityTeleportEvent;
import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.llamalad7.mixinextras.injector.wrapoperation.WrapOperation;
import com.llamalad7.mixinextras.sugar.Local;
import com.llamalad7.mixinextras.sugar.Share;
import com.llamalad7.mixinextras.sugar.ref.LocalRef;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.projectile.ThrownEnderpearl;
import net.minecraft.world.phys.HitResult;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@Mixin(ThrownEnderpearl.class)
abstract class EnderPearlTeleportMixin {
    // 玩家已通过传送条件检查，此时还没尝试生成末影螨。
    @Inject(method = "onHit", at = @At(value = "INVOKE",
            target = "Lnet/minecraft/util/RandomSource;nextFloat()F"), cancellable = true, require = 1)
    private void ec5$land(HitResult hit, CallbackInfo ci, @Local ServerPlayer player,
                          @Share("landing") LocalRef<EntityTeleportEvent.EnderPearl> landing) {
        ThrownEnderpearl pearl = (ThrownEnderpearl) (Object) this;
        var event = ForgeEventFactory.onEnderPearlLand(player, pearl.getX(), pearl.getY(), pearl.getZ(), pearl, 5.0F, hit);
        if (event.isCanceled()) {
            pearl.discard();
            ci.cancel();
        } else {
            landing.set(event);
        }
    }

    @WrapOperation(method = "onHit", at = @At(value = "INVOKE",
            target = "Lnet/minecraft/server/level/ServerPlayer;dismountTo(DDD)V"), require = 1)
    private void ec5$dismount(ServerPlayer player, double x, double y, double z, Operation<Void> original,
                              @Share("landing") LocalRef<EntityTeleportEvent.EnderPearl> landing) {
        var event = landing.get();
        original.call(player, event.getTargetX(), event.getTargetY(), event.getTargetZ());
    }

    @WrapOperation(method = "onHit", at = @At(value = "INVOKE", ordinal = 0,
            target = "Lnet/minecraft/world/entity/Entity;teleportTo(DDD)V"), require = 1)
    private void ec5$teleport(Entity player, double x, double y, double z, Operation<Void> original,
                              @Share("landing") LocalRef<EntityTeleportEvent.EnderPearl> landing) {
        var event = landing.get();
        original.call(player, event.getTargetX(), event.getTargetY(), event.getTargetZ());
    }

    @WrapOperation(method = "onHit", at = @At(value = "INVOKE",
            target = "Lnet/minecraft/world/entity/Entity;hurt(Lnet/minecraft/world/damagesource/DamageSource;F)Z"), require = 1)
    private boolean ec5$landingDamage(Entity player, DamageSource damage, float amount, Operation<Boolean> original,
                                      @Share("landing") LocalRef<EntityTeleportEvent.EnderPearl> landing) {
        return original.call(player, damage, landing.get().getAttackDamage());
    }
}
