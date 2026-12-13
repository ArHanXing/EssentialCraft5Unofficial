package com.flameforge.essentialcraft5.mixin.living;

import com.flameforge.essentialcraft5.shim.core.living.EntityTicks;
import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.llamalad7.mixinextras.injector.wrapoperation.WrapOperation;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.world.entity.Entity;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;

@Mixin(ClientLevel.class)
public abstract class ClientLevelTickMixin {
    @WrapOperation(method = "tickNonPassenger", require = 1, at = @At(value = "INVOKE",
            target = "Lnet/minecraft/world/entity/Entity;tick()V"))
    private void ec5$tickEntity(Entity entity, Operation<Void> original) {
        EntityTicks.tick(entity, original);
    }
}
