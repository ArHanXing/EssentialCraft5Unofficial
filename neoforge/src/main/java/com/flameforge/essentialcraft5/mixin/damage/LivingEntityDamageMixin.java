package com.flameforge.essentialcraft5.mixin.damage;

import com.flameforge.essentialcraft5.event.damage.ECDamageHooks;
import com.llamalad7.mixinextras.injector.ModifyExpressionValue;
import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.llamalad7.mixinextras.injector.wrapoperation.WrapOperation;
import com.llamalad7.mixinextras.sugar.Local;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.entity.LivingEntity;
import net.neoforged.neoforge.common.damagesource.DamageContainer;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;

@Mixin(LivingEntity.class)
public abstract class LivingEntityDamageMixin {
    // 借 actuallyHurt 开头那个无敌判定：已经无敌就不发；要停下时假装无敌，整段跳过
    @ModifyExpressionValue(method = "actuallyHurt", at = @At(value = "INVOKE",
            target = "Lnet/minecraft/world/entity/LivingEntity;isInvulnerableTo(Lnet/minecraft/world/damagesource/DamageSource;)Z"))
    private boolean ec5$fireHurt(boolean invulnerable, @Local(argsOnly = true) DamageSource source) {
        return invulnerable || ECDamageHooks.fireHurt((LivingEntity) (Object) this, source);
    }

    @WrapOperation(method = "hurt", at = @At(value = "INVOKE",
            target = "Lnet/neoforged/neoforge/common/CommonHooks;onEntityIncomingDamage(Lnet/minecraft/world/entity/LivingEntity;Lnet/neoforged/neoforge/common/damagesource/DamageContainer;)Z"))
    private boolean ec5$dropCancelled(LivingEntity entity, DamageContainer container, Operation<Boolean> original) {
        boolean cancelled = original.call(entity, container);
        if (cancelled) {
            ECDamageHooks.dropCancelled(entity, container);
        }
        return cancelled;
    }
}
