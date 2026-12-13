package com.flameforge.essentialcraft5.mixin.seal;

import com.flameforge.essentialcraft5.entity.boss.seal.CalamitySeal;
import com.llamalad7.mixinextras.injector.ModifyExpressionValue;
import com.llamalad7.mixinextras.injector.ModifyReturnValue;
import com.llamalad7.mixinextras.sugar.Local;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.ListTag;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.enchantment.Enchantment;
import net.minecraft.world.item.enchantment.EnchantmentHelper;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.ModifyVariable;

import java.util.Map;

@Mixin(EnchantmentHelper.class)
abstract class EnchantmentHelperSealMixin {
    @ModifyReturnValue(method = "getItemEnchantmentLevel", at = @At("RETURN"), require = 1)
    private static int ec5$sealLevel(int level, Enchantment enchantment, ItemStack stack) {
        return CalamitySeal.level(stack, enchantment, level);
    }

    @ModifyReturnValue(method = "getEnchantments", at = @At("RETURN"), require = 1)
    private static Map<Enchantment, Integer> ec5$sealTable(Map<Enchantment, Integer> enchantments, ItemStack stack) {
        return CalamitySeal.filterTable(stack, enchantments);
    }

    @ModifyVariable(method = "setEnchantments", at = @At("HEAD"), argsOnly = true, ordinal = 0, require = 1)
    private static Map<Enchantment, Integer> ec5$sealRestore(Map<Enchantment, Integer> enchantments,
                                                             @Local(argsOnly = true) ItemStack stack) {
        return CalamitySeal.restoreHidden(stack, enchantments);
    }

    @ModifyExpressionValue(method = "runIterationOnItem", at = @At(value = "INVOKE",
            target = "Lnet/minecraft/world/item/ItemStack;getEnchantmentTags()Lnet/minecraft/nbt/ListTag;"), require = 1)
    private static ListTag ec5$sealEffects(ListTag entries, @Local(argsOnly = true) ItemStack stack) {
        if (entries.isEmpty() || !CalamitySeal.isSealedStack(stack)) {
            return entries;
        }
        // 原版按原顺序逐条执行效果。只筛这次遍历，不能动存档标签或合并同名记录。
        ListTag visible = new ListTag();
        for (int i = 0; i < entries.size(); i++) {
            CompoundTag entry = entries.getCompound(i);
            ResourceLocation id = EnchantmentHelper.getEnchantmentId(entry);
            Enchantment enchantment = id == null ? null : BuiltInRegistries.ENCHANTMENT.get(id);
            if (!CalamitySeal.isSealed(stack, enchantment, false)) {
                visible.add(entry);
            }
        }
        return visible;
    }
}
