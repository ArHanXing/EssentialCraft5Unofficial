package com.flameforge.essentialcraft5.mixin.world;

import com.flameforge.essentialcraft5.shim.core.wire.TravelGate;
import net.minecraft.world.level.portal.DimensionTransition;
import com.llamalad7.mixinextras.injector.wrapmethod.WrapMethod;
import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.RelativeMovement;
import org.spongepowered.asm.mixin.Mixin;

import java.util.Set;

@Mixin(ServerPlayer.class)
abstract class PlayerTravelMixin {
    @WrapMethod(method = "changeDimension", require = 1)
    private Entity ec5$dimension(DimensionTransition target, Operation<Entity> original) {
        return TravelGate.run((ServerPlayer) (Object) this, target.newLevel(), null, () -> original.call(target));
    }

    @WrapMethod(method = "teleportTo(Lnet/minecraft/server/level/ServerLevel;DDDLjava/util/Set;FF)Z", require = 1)
    private boolean ec5$teleport(ServerLevel target, double x, double y, double z, Set<RelativeMovement> relative,
                                 float yaw, float pitch, Operation<Boolean> original) {
        return TravelGate.run((ServerPlayer) (Object) this, target, false,
                () -> original.call(target, x, y, z, relative, yaw, pitch));
    }

    @WrapMethod(method = "teleportTo(Lnet/minecraft/server/level/ServerLevel;DDDFF)V", require = 1)
    private void ec5$move(ServerLevel target, double x, double y, double z, float yaw, float pitch,
                          Operation<Void> original) {
        TravelGate.run((ServerPlayer) (Object) this, target, null,
                () -> original.call(target, x, y, z, yaw, pitch));
    }
}
