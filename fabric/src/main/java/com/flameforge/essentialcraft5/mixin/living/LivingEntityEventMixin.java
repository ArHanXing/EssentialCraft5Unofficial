package com.flameforge.essentialcraft5.mixin.living;

import com.flameforge.essentialcraft5.shim.common.CommonHooks;
import com.flameforge.essentialcraft5.shim.common.extensions.ILivingEntityExtension;
import com.flameforge.essentialcraft5.shim.event.entity.living.LivingDeathEvent;
import com.flameforge.essentialcraft5.shim.event.entity.living.LivingEvent;
import com.flameforge.essentialcraft5.shim.event.entity.living.LivingHealEvent;
import com.flameforge.essentialcraft5.shim.event.entity.living.LivingKnockBackEvent;
import com.flameforge.essentialcraft5.shim.event.entity.living.MobEffectEvent;
import com.llamalad7.mixinextras.injector.ModifyReturnValue;
import com.llamalad7.mixinextras.injector.wrapmethod.WrapMethod;
import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.llamalad7.mixinextras.injector.wrapoperation.WrapOperation;
import com.llamalad7.mixinextras.sugar.Local;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.effect.MobEffectInstance;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

import static com.flameforge.essentialcraft5.shim.core.ShimLoading.GAME_BUS;

@Mixin(LivingEntity.class)
public abstract class LivingEntityEventMixin implements ILivingEntityExtension {
    @Inject(method = "die", at = @At("HEAD"), cancellable = true, require = 1)
    private void ec5$death(DamageSource source, CallbackInfo callback) {
        LivingEntity entity = (LivingEntity) (Object) this;
        // Player.die 调父类后仍会掉物品，玩家要在自己的入口拦。
        if (!(entity instanceof Player) && GAME_BUS.post(new LivingDeathEvent(entity, source)).isCanceled()) {
            callback.cancel();
        }
    }

    @Inject(method = "jumpFromGround", at = @At("TAIL"), require = 1)
    private void ec5$jump(CallbackInfo callback) {
        CommonHooks.onLivingJump((LivingEntity) (Object) this);
    }

    @WrapMethod(method = "heal", require = 1)
    private void ec5$heal(float amount, Operation<Void> original) {
        LivingHealEvent event = new LivingHealEvent((LivingEntity) (Object) this, amount);
        if (!GAME_BUS.post(event).isCanceled() && event.getAmount() > 0F) {
            original.call(event.getAmount());
        }
    }

    @WrapMethod(method = "knockback", require = 1)
    private void ec5$knockback(double strength, double x, double z, Operation<Void> original) {
        LivingKnockBackEvent event = new LivingKnockBackEvent((LivingEntity) (Object) this, (float) strength, x, z);
        if (!GAME_BUS.post(event).isCanceled()) {
            original.call((double) event.getStrength(), event.getRatioX(), event.getRatioZ());
        }
    }

    @WrapMethod(method = "causeFallDamage", require = 1)
    private boolean ec5$fall(float distance, float multiplier, DamageSource source, Operation<Boolean> original) {
        float[] fall = CommonHooks.onLivingFall((LivingEntity) (Object) this, distance, multiplier);
        return fall != null && original.call(fall[0], fall[1], source);
    }

    @WrapOperation(method = "addEffect(Lnet/minecraft/world/effect/MobEffectInstance;Lnet/minecraft/world/entity/Entity;)Z",
            require = 1, at = @At(value = "INVOKE",
            target = "Lnet/minecraft/world/entity/LivingEntity;canBeAffected(Lnet/minecraft/world/effect/MobEffectInstance;)Z"))
    private boolean ec5$canAddEffect(LivingEntity entity, MobEffectInstance effect, Operation<Boolean> original,
                                     @Local(argsOnly = true) Entity source) {
        return ec5$checkEffect(entity, effect, source, original);
    }

    @WrapOperation(method = "forceAddEffect", require = 1, at = @At(value = "INVOKE",
            target = "Lnet/minecraft/world/entity/LivingEntity;canBeAffected(Lnet/minecraft/world/effect/MobEffectInstance;)Z"))
    private boolean ec5$canForceEffect(LivingEntity entity, MobEffectInstance effect, Operation<Boolean> original,
                                       @Local(argsOnly = true) Entity source) {
        return ec5$checkEffect(entity, effect, source, original);
    }

    // DEFAULT 还要调用原来的 canBeAffected，不能在那个方法里再发事件。
    @Unique
    private static boolean ec5$checkEffect(LivingEntity entity, MobEffectInstance effect, Entity source,
                                           Operation<Boolean> original) {
        MobEffectEvent.Applicable event = GAME_BUS.post(new MobEffectEvent.Applicable(entity, effect, source));
        return switch (event.getResult()) {
            case APPLY -> true;
            case DO_NOT_APPLY -> false;
            case DEFAULT -> original.call(entity, effect);
        };
    }

    @ModifyReturnValue(method = "getVisibilityPercent", at = @At("RETURN"), require = 1)
    private double ec5$visibility(double visibility, Entity observer) {
        LivingEvent.LivingVisibilityEvent event =
                new LivingEvent.LivingVisibilityEvent((LivingEntity) (Object) this, observer, visibility);
        GAME_BUS.post(event);
        return Math.max(0D, event.getVisibilityModifier());
    }

    @WrapOperation(method = "updatingUsingItem", require = 1, at = @At(value = "INVOKE",
            target = "Lnet/minecraft/world/item/ItemStack;isSameItem(Lnet/minecraft/world/item/ItemStack;Lnet/minecraft/world/item/ItemStack;)Z"))
    private boolean ec5$continueUsing(ItemStack hand, ItemStack previous, Operation<Boolean> original) {
        return hand == previous || (original.call(hand, previous) && CommonHooks.canContinueUsing(previous, hand));
    }
}
