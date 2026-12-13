package com.flameforge.essentialcraft5.mixin.living;

import com.flameforge.essentialcraft5.shim.common.CommonHooks;
import com.flameforge.essentialcraft5.shim.event.entity.living.LivingChangeTargetEvent;
import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.llamalad7.mixinextras.injector.wrapoperation.WrapOperation;
import com.llamalad7.mixinextras.sugar.Cancellable;
import com.llamalad7.mixinextras.sugar.Local;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.Mob;
import net.minecraft.world.entity.ai.behavior.StartAttacking;
import net.minecraft.world.entity.ai.behavior.declarative.MemoryAccessor;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

@Mixin(StartAttacking.class)
public abstract class StartAttackingMixin {
    // create 里写入攻击记忆的 lambda。取消时不能清掉上次到不了目标的时间。
    @WrapOperation(method = "method_47123", require = 1, at = @At(value = "INVOKE",
            target = "Lnet/minecraft/world/entity/ai/behavior/declarative/MemoryAccessor;set(Ljava/lang/Object;)V"))
    private static void ec5$rememberTarget(MemoryAccessor<?, ?> memory, Object target, Operation<Void> original,
                                           @Local(argsOnly = true) Mob mob,
                                           @Cancellable CallbackInfoReturnable<Boolean> callback) {
        LivingChangeTargetEvent event = CommonHooks.onLivingChangeTarget(mob, (LivingEntity) target,
                LivingChangeTargetEvent.LivingTargetType.BEHAVIOR_TARGET);
        if (event.isCanceled() || event.getNewAboutToBeSetTarget() == null) {
            callback.setReturnValue(false);
        } else {
            original.call(memory, event.getNewAboutToBeSetTarget());
        }
    }
}
