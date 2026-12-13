package com.flameforge.essentialcraft5.mixin.seal;

import com.flameforge.essentialcraft5.entity.boss.seal.CalamitySeal;
import com.flameforge.essentialcraft5.shim.core.enchant.ItemEnchantmentRules;
import com.llamalad7.mixinextras.injector.ModifyExpressionValue;
import com.llamalad7.mixinextras.injector.ModifyReturnValue;
import com.llamalad7.mixinextras.sugar.Local;
import net.minecraft.core.Holder;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.enchantment.Enchantment;
import net.minecraft.world.item.enchantment.EnchantmentHelper;
import net.minecraft.world.item.enchantment.ItemEnchantments;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.ModifyVariable;

import java.util.stream.Stream;

@Mixin(EnchantmentHelper.class)
abstract class EnchantmentHelperSealMixin {
    @ModifyVariable(method = "getAvailableEnchantmentResults", at = @At("HEAD"), argsOnly = true, ordinal = 0, require = 1)
    private static Stream<Holder<Enchantment>> ec5$primaryItems(Stream<Holder<Enchantment>> choices,
                                                               @Local(argsOnly = true) ItemStack stack) {
        return ItemEnchantmentRules.applies(stack) ? choices.filter(stack::isPrimaryItemFor) : choices;
    }

    @ModifyReturnValue(method = "getItemEnchantmentLevel", at = @At("RETURN"), require = 1)
    private static int ec5$sealLevel(int level, Holder<Enchantment> enchantment, ItemStack stack) {
        return CalamitySeal.level(stack, enchantment, level);
    }

    @ModifyReturnValue(method = "getEnchantmentsForCrafting", at = @At("RETURN"), require = 1)
    private static ItemEnchantments ec5$sealTable(ItemEnchantments enchantments, ItemStack stack) {
        return CalamitySeal.filterTable(stack, enchantments);
    }

    @ModifyVariable(method = "setEnchantments", at = @At("HEAD"), argsOnly = true, ordinal = 0, require = 1)
    private static ItemEnchantments ec5$sealRestore(ItemEnchantments enchantments, @Local(argsOnly = true) ItemStack stack) {
        return CalamitySeal.restoreHidden(stack, enchantments);
    }

    // 只过滤效果遍历用的组件，物品自身和存档仍保留完整附魔。
    @ModifyExpressionValue(method = "runIterationOnItem(Lnet/minecraft/world/item/ItemStack;Lnet/minecraft/world/item/enchantment/EnchantmentHelper$EnchantmentVisitor;)V",
            at = @At(value = "INVOKE", target = "Lnet/minecraft/world/item/ItemStack;getOrDefault(Lnet/minecraft/core/component/DataComponentType;Ljava/lang/Object;)Ljava/lang/Object;"), require = 1)
    private static Object ec5$sealEffects(Object entries, @Local(argsOnly = true) ItemStack stack) {
        return CalamitySeal.filterEffects(stack, (ItemEnchantments) entries);
    }

    @ModifyExpressionValue(method = "runIterationOnItem(Lnet/minecraft/world/item/ItemStack;Lnet/minecraft/world/entity/EquipmentSlot;Lnet/minecraft/world/entity/LivingEntity;Lnet/minecraft/world/item/enchantment/EnchantmentHelper$EnchantmentInSlotVisitor;)V",
            at = @At(value = "INVOKE", target = "Lnet/minecraft/world/item/ItemStack;get(Lnet/minecraft/core/component/DataComponentType;)Ljava/lang/Object;"), require = 1)
    private static Object ec5$sealSlotEffects(Object entries, @Local(argsOnly = true) ItemStack stack) {
        return CalamitySeal.filterEffects(stack, (ItemEnchantments) entries);
    }

    @ModifyExpressionValue(method = "hasTag", at = @At(value = "INVOKE",
            target = "Lnet/minecraft/world/item/ItemStack;getOrDefault(Lnet/minecraft/core/component/DataComponentType;Ljava/lang/Object;)Ljava/lang/Object;"), require = 1)
    private static Object ec5$sealTags(Object entries, @Local(argsOnly = true) ItemStack stack) {
        return CalamitySeal.filterEffects(stack, (ItemEnchantments) entries);
    }
}
