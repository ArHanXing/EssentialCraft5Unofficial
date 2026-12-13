package com.flameforge.essentialcraft5.mixin.world;

import com.flameforge.essentialcraft5.shim.event.ForgeEventFactory;
import com.llamalad7.mixinextras.sugar.Local;
import com.llamalad7.mixinextras.sugar.ref.LocalRef;
import net.minecraft.core.BlockPos;
import net.minecraft.world.entity.monster.Shulker;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

@Mixin(Shulker.class)
abstract class ShulkerEnderTeleportMixin {
    @Inject(method = "teleportSomewhere", at = @At(value = "INVOKE",
            target = "Lnet/minecraft/world/entity/monster/Shulker;unRide()V"), cancellable = true, require = 1)
    private void ec5$teleport(CallbackInfoReturnable<Boolean> cir, @Local(ordinal = 1) LocalRef<BlockPos> target) {
        BlockPos pos = target.get();
        var event = ForgeEventFactory.onEnderTeleport((Shulker) (Object) this, pos.getX(), pos.getY(), pos.getZ());
        if (event.isCanceled()) {
            cir.setReturnValue(false);
        } else {
            target.set(BlockPos.containing(event.getTargetX(), event.getTargetY(), event.getTargetZ()));
        }
    }
}
