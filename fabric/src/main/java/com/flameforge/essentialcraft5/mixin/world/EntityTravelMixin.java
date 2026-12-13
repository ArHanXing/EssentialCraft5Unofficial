package com.flameforge.essentialcraft5.mixin.world;

import com.flameforge.essentialcraft5.shim.core.wire.TravelGate;
import com.llamalad7.mixinextras.injector.wrapmethod.WrapMethod;
import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import net.minecraft.world.level.portal.DimensionTransition;
import net.minecraft.world.entity.Entity;
import org.spongepowered.asm.mixin.Mixin;

@Mixin(Entity.class)
abstract class EntityTravelMixin {
    @WrapMethod(method = "changeDimension", require = 1)
    private Entity ec5$changeDimension(DimensionTransition target, Operation<Entity> original) {
        return TravelGate.run((Entity) (Object) this, target.newLevel(), null, () -> original.call(target));
    }
}
