package com.flameforge.essentialcraft5.mixin.living;

import com.flameforge.essentialcraft5.shim.core.item.ItemHooks;
import com.llamalad7.mixinextras.injector.ModifyExpressionValue;
import com.llamalad7.mixinextras.injector.ModifyReturnValue;
import com.llamalad7.mixinextras.sugar.Local;
import com.llamalad7.mixinextras.sugar.ref.LocalIntRef;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.item.Item;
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

    // 原版转调时只保留 ServerPlayer，其余穿戴者随本次损坏回调传递，避免嵌套扣耐久时串用。
    @ModifyArg(method = "hurtAndBreak(ILnet/minecraft/world/entity/LivingEntity;Lnet/minecraft/world/entity/EquipmentSlot;)V",
            at = @At(value = "INVOKE", target = "Lnet/minecraft/world/item/ItemStack;hurtAndBreak(ILnet/minecraft/server/level/ServerLevel;Lnet/minecraft/server/level/ServerPlayer;Ljava/util/function/Consumer;)V"),
            index = 3, require = 1)
    private Consumer<Item> ec5$keepWearer(Consumer<Item> broken, @Local(argsOnly = true) LivingEntity wearer) {
        if (wearer instanceof ServerPlayer || !ItemHooks.local((ItemStack) (Object) this)) {
            return broken;
        }
        return new ItemHooks.EquippedBreak(wearer, broken);
    }

    @ModifyExpressionValue(method = "hurtAndBreak(ILnet/minecraft/server/level/ServerLevel;Lnet/minecraft/server/level/ServerPlayer;Ljava/util/function/Consumer;)V",
            at = @At(value = "INVOKE", target = "Lnet/minecraft/world/item/ItemStack;isDamageableItem()Z"), require = 1)
    private boolean ec5$damage(boolean damageable, @Local(argsOnly = true) LocalIntRef amount,
                               @Local(argsOnly = true) ServerPlayer player, @Local(argsOnly = true) Consumer<Item> broken) {
        ItemStack stack = (ItemStack) (Object) this;
        if (!damageable || !ItemHooks.local(stack)) {
            return damageable;
        }
        if (broken instanceof ItemHooks.EquippedBreak equipped) {
            amount.set(stack.getItem().damageItem(stack, amount.get(), equipped.wearer(), equipped.callback()));
            return !equipped.wearer().hasInfiniteMaterials();
        }
        amount.set(stack.getItem().damageItem(stack, amount.get(), player, broken));
        return true;
    }
}
