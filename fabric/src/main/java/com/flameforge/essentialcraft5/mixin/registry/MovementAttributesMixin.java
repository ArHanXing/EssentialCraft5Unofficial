package com.flameforge.essentialcraft5.mixin.registry;

import com.flameforge.essentialcraft5.shim.common.ForgeMod;
import com.llamalad7.mixinextras.injector.ModifyReturnValue;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.ai.attributes.AttributeInstance;
import net.minecraft.world.entity.ai.attributes.AttributeSupplier;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.ModifyArg;

@Mixin(LivingEntity.class)
abstract class MovementAttributesMixin {
    @ModifyReturnValue(method = "createLivingAttributes", at = @At("RETURN"), require = 1)
    private static AttributeSupplier.Builder ec5$movementAttributes(AttributeSupplier.Builder attributes) {
        return attributes.add(ForgeMod.STEP_HEIGHT_ADDITION.get()).add(ForgeMod.SWIM_SPEED.get());
    }

    // travel 的第二个 moveRelative 处理熔岩，不应吃到水中的速度加成。
    @ModifyArg(method = "travel", index = 0, require = 1,
            at = @At(value = "INVOKE", ordinal = 0, target = "Lnet/minecraft/world/entity/LivingEntity;moveRelative(FLnet/minecraft/world/phys/Vec3;)V"))
    private float ec5$swim(float speed) {
        LivingEntity entity = (LivingEntity) (Object) this;
        AttributeInstance attribute = entity.getAttribute(ForgeMod.SWIM_SPEED.get());
        return attribute == null ? speed : speed * (float) attribute.getValue();
    }
}
