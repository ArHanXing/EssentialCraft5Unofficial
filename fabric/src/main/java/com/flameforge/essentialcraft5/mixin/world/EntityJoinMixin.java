package com.flameforge.essentialcraft5.mixin.world;

import com.flameforge.essentialcraft5.shim.core.ShimLoading;
import com.flameforge.essentialcraft5.shim.core.wire.EntityEvents;
import com.flameforge.essentialcraft5.shim.event.entity.EntityJoinLevelEvent;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.Mob;
import net.minecraft.world.level.entity.EntityAccess;
import net.minecraft.world.level.entity.PersistentEntitySectionManager;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

@Mixin(PersistentEntitySectionManager.class)
abstract class EntityJoinMixin {
    @Inject(method = "addEntity(Lnet/minecraft/world/level/entity/EntityAccess;Z)Z",
            at = @At("HEAD"), cancellable = true, require = 1)
    private void ec5$join(EntityAccess access, boolean fromDisk, CallbackInfoReturnable<Boolean> cir) {
        if (access instanceof Entity entity) {
            if (entity instanceof Mob mob && mob.isSpawnCancelled()
                    || ShimLoading.GAME_BUS.post(new EntityJoinLevelEvent(entity, entity.level(), fromDisk)).isCanceled()) {
                cir.setReturnValue(false);
            }
        }
    }

    // 未跟踪的区块也能接收实体，改变跟踪范围不算重新进出世界。
    @Inject(method = "addEntity(Lnet/minecraft/world/level/entity/EntityAccess;Z)Z",
            at = @At("RETURN"), require = 1)
    private void ec5$added(EntityAccess access, boolean fromDisk, CallbackInfoReturnable<Boolean> cir) {
        if (cir.getReturnValueZ() && access instanceof Entity entity && !entity.isRemoved()) {
            EntityEvents.membership(entity, true);
        }
    }
}
