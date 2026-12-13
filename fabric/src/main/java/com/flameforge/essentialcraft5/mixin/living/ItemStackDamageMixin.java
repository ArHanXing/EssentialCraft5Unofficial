package com.flameforge.essentialcraft5.mixin.living;

import com.flameforge.essentialcraft5.shim.core.item.ItemHooks;
import com.llamalad7.mixinextras.injector.ModifyReturnValue;
import com.llamalad7.mixinextras.sugar.Local;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.item.ItemStack;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.ModifyArg;

import java.util.function.Consumer;

@Mixin(ItemStack.class)
abstract class ItemStackDamageMixin {
    @ModifyReturnValue(method = "isDamageableItem", at = @At("RETURN"), require = 1)
    private boolean ec5$isDamageable(boolean value) {
        ItemStack stack = (ItemStack) (Object) this;
        return value && (!ItemHooks.local(stack) || stack.getItem().isDamageable(stack));
    }

    @ModifyArg(method = "hurtAndBreak", at = @At(value = "INVOKE",
            target = "Lnet/minecraft/world/item/ItemStack;hurt(ILnet/minecraft/util/RandomSource;Lnet/minecraft/server/level/ServerPlayer;)Z"),
            index = 0, require = 1)
    private int ec5$damage(int amount, @Local(argsOnly = true) LivingEntity owner,
                           @Local(argsOnly = true) Consumer<LivingEntity> broken) {
        ItemStack stack = (ItemStack) (Object) this;
        return ItemHooks.local(stack) ? stack.getItem().damageItem(stack, amount, owner, broken) : amount;
    }
}
