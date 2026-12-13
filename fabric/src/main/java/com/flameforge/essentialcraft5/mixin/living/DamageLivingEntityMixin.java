package com.flameforge.essentialcraft5.mixin.living;

import com.flameforge.essentialcraft5.shim.core.damage.DamageHooks;
import com.flameforge.essentialcraft5.shim.event.entity.living.ShieldBlockEvent;
import com.llamalad7.mixinextras.injector.ModifyExpressionValue;
import com.llamalad7.mixinextras.injector.v2.WrapWithCondition;
import com.llamalad7.mixinextras.sugar.Local;
import com.llamalad7.mixinextras.sugar.Share;
import com.llamalad7.mixinextras.sugar.ref.LocalBooleanRef;
import com.llamalad7.mixinextras.sugar.ref.LocalFloatRef;
import com.llamalad7.mixinextras.sugar.ref.LocalRef;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.entity.LivingEntity;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.ModifyVariable;
import org.spongepowered.asm.mixin.injection.Slice;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

@Mixin(LivingEntity.class)
public abstract class DamageLivingEntityMixin {
    @ModifyExpressionValue(method = "hurt", require = 1, at = @At(value = "INVOKE",
            target = "Lnet/minecraft/world/entity/LivingEntity;isDamageSourceBlocked(Lnet/minecraft/world/damagesource/DamageSource;)Z"))
    private boolean ec5$checkShield(boolean blocked, @Local(argsOnly = true) DamageSource source,
                                    @Local(argsOnly = true) float amount, @Share("shield") LocalRef<ShieldBlockEvent> shield) {
        if (!blocked) {
            return false;
        }
        ShieldBlockEvent event = DamageHooks.shield((LivingEntity) (Object) this, source, amount);
        shield.set(event);
        return !event.isCanceled();
    }

    @WrapWithCondition(method = "hurt", require = 1, at = @At(value = "INVOKE",
            target = "Lnet/minecraft/world/entity/LivingEntity;hurtCurrentlyUsedShield(F)V"))
    private boolean ec5$wearShield(LivingEntity entity, float amount, @Share("shield") LocalRef<ShieldBlockEvent> shield) {
        return shield.get() == null || shield.get().shieldTakesDamage();
    }

    // 原版把格挡按全挡结算。第 4、5 格分别是全挡标记和挡下的量，部分格挡要在冰冻倍率前补回余量。
    @Inject(method = "hurt", require = 1, at = @At(value = "FIELD",
            target = "Lnet/minecraft/tags/DamageTypeTags;IS_FREEZING:Lnet/minecraft/tags/TagKey;"))
    private void ec5$partialBlock(CallbackInfoReturnable<Boolean> callback,
                                   @Share("shield") LocalRef<ShieldBlockEvent> shield,
                                   @Local(argsOnly = true) LocalFloatRef amount,
                                   @Local(index = 4) LocalBooleanRef full, @Local(index = 5) LocalFloatRef absorbed) {
        ShieldBlockEvent event = shield.get();
        if (full.get() && event != null && event.getBlockedDamage() < event.getOriginalBlockedDamage()) {
            amount.set(event.getOriginalBlockedDamage() - event.getBlockedDamage());
            absorbed.set(event.getBlockedDamage());
            full.set(false);
        }
    }

    @ModifyExpressionValue(method = "actuallyHurt", require = 1, at = @At(value = "INVOKE",
            target = "Lnet/minecraft/world/entity/LivingEntity;isInvulnerableTo(Lnet/minecraft/world/damagesource/DamageSource;)Z"))
    private boolean ec5$beforeArmor(boolean invulnerable, @Local(argsOnly = true) DamageSource source,
                                    @Local(argsOnly = true) LocalFloatRef amount) {
        if (invulnerable) {
            return true;
        }
        float changed = DamageHooks.beforeArmor((LivingEntity) (Object) this, source, amount.get());
        if (changed <= 0F) {
            return true;
        }
        amount.set(changed);
        return false;
    }

    // 非玩家先记攻击方的吸收统计，再用剩余伤害发事件。
    @ModifyVariable(method = "actuallyHurt", argsOnly = true, require = 1, at = @At(value = "LOAD", ordinal = 0),
            slice = @Slice(from = @At(value = "FIELD",
                    target = "Lnet/minecraft/stats/Stats;DAMAGE_DEALT_ABSORBED:Lnet/minecraft/resources/ResourceLocation;")))
    private float ec5$afterAbsorption(float amount, DamageSource source) {
        return DamageHooks.afterAbsorption((LivingEntity) (Object) this, source, amount);
    }
}
