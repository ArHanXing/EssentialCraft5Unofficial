package com.flameforge.essentialcraft5.mixin.living;

import java.util.Stack;

import com.flameforge.essentialcraft5.event.damage.ECDamageHooks;
import com.flameforge.essentialcraft5.shim.common.damagesource.DamageContainer;
import com.flameforge.essentialcraft5.shim.core.damage.DamageContainerHolder;
import com.flameforge.essentialcraft5.shim.core.damage.DamageHooks;
import com.llamalad7.mixinextras.injector.ModifyExpressionValue;
import com.llamalad7.mixinextras.injector.wrapmethod.WrapMethod;
import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.llamalad7.mixinextras.injector.wrapoperation.WrapOperation;
import com.llamalad7.mixinextras.sugar.Local;
import com.llamalad7.mixinextras.sugar.Share;
import com.llamalad7.mixinextras.sugar.ref.LocalBooleanRef;
import com.llamalad7.mixinextras.sugar.ref.LocalFloatRef;
import com.llamalad7.mixinextras.sugar.ref.LocalRef;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.entity.LivingEntity;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.ModifyArg;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

@Mixin(LivingEntity.class)
public abstract class DamageLivingEntityMixin implements DamageContainerHolder {
    @Unique
    private final Stack<DamageContainer> ec5$damageContainers = new Stack<>();

    @Override
    public Stack<DamageContainer> ec5$damageContainers() {
        return ec5$damageContainers;
    }

    // 反伤能在同一实体上重入。包括取消和异常在内，每次只取走自己压入的容器。
    @WrapMethod(method = "hurt", require = 1)
    private boolean ec5$damageScope(DamageSource source, float amount, Operation<Boolean> original) {
        DamageContainer hit = ec5$damageContainers.push(new DamageContainer(source, amount));
        try {
            return original.call(source, amount);
        } finally {
            if (!ec5$damageContainers.isEmpty() && ec5$damageContainers.peek() == hit) {
                ec5$damageContainers.pop();
            } else {
                ec5$damageContainers.remove(hit);
            }
        }
    }

    @ModifyExpressionValue(method = "hurt", require = 1, at = @At(value = "INVOKE",
            target = "Lnet/minecraft/world/entity/LivingEntity;isDamageSourceBlocked(Lnet/minecraft/world/damagesource/DamageSource;)Z"))
    private boolean ec5$shield(boolean blocked) {
        return DamageHooks.shield((LivingEntity) (Object) this, blocked);
    }

    @WrapOperation(method = "hurt", require = 1, at = @At(value = "INVOKE",
            target = "Lnet/minecraft/world/entity/LivingEntity;hurtCurrentlyUsedShield(F)V"))
    private void ec5$wearShield(LivingEntity entity, float incoming, Operation<Void> original) {
        DamageContainer hit = ECDamageHooks.current(entity);
        float wear = hit == null ? incoming : hit.getShieldDamage();
        if (wear > 0F) {
            original.call(entity, wear);
        }
    }

    // 原版全挡会把伤害清零。冰冻倍率前还原余量，第 4、5 格分别是全挡标记和挡下的量。
    @Inject(method = "hurt", require = 1, at = @At(value = "FIELD",
            target = "Lnet/minecraft/tags/DamageTypeTags;IS_FREEZING:Lnet/minecraft/tags/TagKey;"))
    private void ec5$partialBlock(CallbackInfoReturnable<Boolean> callback,
                                   @Local(argsOnly = true) LocalFloatRef amount,
                                   @Local(index = 4) LocalBooleanRef full, @Local(index = 5) LocalFloatRef absorbed) {
        if (full.get()) {
            DamageContainer hit = ECDamageHooks.current((LivingEntity) (Object) this);
            if (hit != null && hit.getNewDamage() > 0F) {
                amount.set(hit.getNewDamage());
                absorbed.set(hit.getBlockedDamage());
                full.set(false);
            }
        }
    }

    @ModifyExpressionValue(method = "actuallyHurt", require = 1, at = @At(value = "INVOKE",
            target = "Lnet/minecraft/world/entity/LivingEntity;isInvulnerableTo(Lnet/minecraft/world/damagesource/DamageSource;)Z"))
    private boolean ec5$fireHurt(boolean invulnerable, @Local(argsOnly = true) DamageSource source) {
        return invulnerable || ECDamageHooks.fireHurt((LivingEntity) (Object) this, source);
    }

    @Inject(method = "actuallyHurt", require = 1, at = @At("HEAD"))
    private void ec5$livingEnter(DamageSource source, float amount, CallbackInfo callback) {
        DamageHooks.enter((LivingEntity) (Object) this, amount);
    }

    @ModifyArg(method = "actuallyHurt", index = 1, require = 1, at = @At(value = "INVOKE",
            target = "Lnet/minecraft/world/entity/LivingEntity;getDamageAfterArmorAbsorb(Lnet/minecraft/world/damagesource/DamageSource;F)F"))
    private float ec5$livingArmorInput(float amount) {
        return DamageHooks.armorInput((LivingEntity) (Object) this, amount);
    }

    @ModifyExpressionValue(method = "actuallyHurt", require = 1, at = @At(value = "INVOKE",
            target = "Lnet/minecraft/world/entity/LivingEntity;getDamageAfterArmorAbsorb(Lnet/minecraft/world/damagesource/DamageSource;F)F"))
    private float ec5$livingAfterArmor(float amount) {
        DamageHooks.afterArmor((LivingEntity) (Object) this, amount);
        return amount;
    }

    @ModifyExpressionValue(method = "actuallyHurt", require = 1, at = @At(value = "INVOKE",
            target = "Lnet/minecraft/world/entity/LivingEntity;getDamageAfterMagicAbsorb(Lnet/minecraft/world/damagesource/DamageSource;F)F"))
    private float ec5$livingBeforeAbsorption(float amount, @Share("post") LocalRef<DamageContainer> post) {
        LivingEntity entity = (LivingEntity) (Object) this;
        DamageContainer hit = ECDamageHooks.current(entity);
        if (hit == null) {
            return amount;
        }
        post.set(hit);
        return DamageHooks.beforeAbsorption(entity, hit, amount);
    }

    @Inject(method = "actuallyHurt", require = 1, at = @At("RETURN"))
    private void ec5$livingLeave(DamageSource source, float amount, CallbackInfo callback,
                                  @Share("post") LocalRef<DamageContainer> post) {
        DamageHooks.finish((LivingEntity) (Object) this, post.get());
    }
}
