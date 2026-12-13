package com.flameforge.essentialcraft5.mixin.world;

import com.flameforge.essentialcraft5.shim.event.ForgeEventFactory;
import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.llamalad7.mixinextras.injector.wrapoperation.WrapOperation;
import net.minecraft.world.entity.monster.EnderMan;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;

@Mixin(EnderMan.class)
abstract class EnderManTeleportMixin {
    @WrapOperation(method = "teleport(DDD)Z", at = @At(value = "INVOKE",
            target = "Lnet/minecraft/world/entity/monster/EnderMan;randomTeleport(DDDZ)Z"), require = 1)
    private boolean ec5$teleport(EnderMan mob, double x, double y, double z, boolean particles,
                                 Operation<Boolean> original) {
        var event = ForgeEventFactory.onEnderTeleport(mob, x, y, z);
        return !event.isCanceled() && original.call(mob, event.getTargetX(), event.getTargetY(),
                event.getTargetZ(), particles);
    }
}
