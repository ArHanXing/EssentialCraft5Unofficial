package com.flameforge.essentialcraft5.mixin.living;

import com.flameforge.essentialcraft5.shim.common.CommonHooks;
import com.flameforge.essentialcraft5.shim.event.entity.living.LivingChangeTargetEvent;
import com.llamalad7.mixinextras.injector.wrapmethod.WrapMethod;
import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.Mob;
import org.spongepowered.asm.mixin.Mixin;

@Mixin(Mob.class)
public abstract class MobTargetMixin {
    @WrapMethod(method = "setTarget", require = 1)
    private void ec5$setTarget(LivingEntity target, Operation<Void> original) {
        LivingChangeTargetEvent event = CommonHooks.onLivingChangeTarget((Mob) (Object) this, target,
                LivingChangeTargetEvent.LivingTargetType.MOB_TARGET);
        if (!event.isCanceled()) {
            original.call(event.getNewAboutToBeSetTarget());
        }
    }
}
