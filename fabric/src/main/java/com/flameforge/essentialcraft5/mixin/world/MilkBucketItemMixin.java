package com.flameforge.essentialcraft5.mixin.world;

import java.util.List;

import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.llamalad7.mixinextras.injector.wrapoperation.WrapOperation;
import net.minecraft.world.effect.MobEffectInstance;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.item.MilkBucketItem;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;

@Mixin(MilkBucketItem.class)
abstract class MilkBucketItemMixin {
    @WrapOperation(method = "finishUsingItem", at = @At(value = "INVOKE",
            target = "Lnet/minecraft/world/entity/LivingEntity;removeAllEffects()Z"), require = 1)
    private boolean essentialcraft5$cure(LivingEntity entity, Operation<Boolean> original) {
        // 原版到这里已扣掉牛奶，手里那一格可能为空。
        MilkBucketItem milk = (MilkBucketItem) (Object) this;
        List<MobEffectInstance> effects = List.copyOf(entity.getActiveEffects());
        var curable = effects.stream().filter(effect -> effect.getEffect().getCurativeItems().stream()
                .anyMatch(stack -> stack.is(milk))).toList();
        if (curable.size() == effects.size()) {
            return original.call(entity);
        }
        boolean changed = false;
        for (MobEffectInstance effect : curable) {
            changed |= entity.removeEffect(effect.getEffect());
        }
        return changed;
    }
}
