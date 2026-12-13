package com.flameforge.essentialcraft5.data;

import net.minecraft.core.Holder;
import net.minecraft.core.component.DataComponents;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.chat.Component;
import net.minecraft.world.effect.MobEffectInstance;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.alchemy.Potion;
import net.minecraft.world.item.alchemy.PotionContents;
import net.minecraft.world.item.component.CustomData;
import net.minecraft.world.item.component.DyedItemColor;
import net.minecraft.world.item.enchantment.Enchantment;
import net.minecraft.world.item.enchantment.EnchantmentHelper;
import net.minecraft.world.item.enchantment.ItemEnchantments;

import javax.annotation.Nullable;
import java.util.ArrayList;
import java.util.List;

/**
 * 原版语义的物品数据：1.20.1 写在 display、StoredEnchantments、Potion、EntityTag、RepairCost 这些键里的，
 * 1.21.1 各有原版组件。走原版组件，别的模组和原版界面才认。
 */
public final class VanillaStackData {

    private VanillaStackData() {
    }

    public static boolean hasDyeColor(ItemStack stack) {
        return stack.has(DataComponents.DYED_COLOR);
    }

    public static int dyeColor(ItemStack stack, int fallback) {
        return DyedItemColor.getOrDefault(stack, fallback);
    }

    public static void setDyeColor(ItemStack stack, int rgb) {
        DyedItemColor old = stack.get(DataComponents.DYED_COLOR);
        stack.set(DataComponents.DYED_COLOR, new DyedItemColor(rgb & 0xFFFFFF, old == null || old.showInTooltip()));
    }

    public static void clearDyeColor(ItemStack stack) {
        stack.remove(DataComponents.DYED_COLOR);
    }

    public static boolean hasCustomName(ItemStack stack) {
        return stack.has(DataComponents.CUSTOM_NAME);
    }

    @Nullable
    public static Component customName(ItemStack stack) {
        return stack.get(DataComponents.CUSTOM_NAME);
    }

    /** null 相当于 1.20.1 的 resetHoverName */
    public static void setCustomName(ItemStack stack, @Nullable Component name) {
        if (name == null) {
            stack.remove(DataComponents.CUSTOM_NAME);
        } else {
            stack.set(DataComponents.CUSTOM_NAME, name);
        }
    }

    // 附魔书存的那份和工具身上那份由 EnchantmentHelper 按物品分开

    public static ItemEnchantments enchantments(ItemStack stack) {
        return EnchantmentHelper.getEnchantmentsForCrafting(stack);
    }

    /** 和 1.20.1 的 EnchantedBookItem.addEnchantment 一样：已有同一附魔时取较高的等级 */
    public static void addEnchantment(ItemStack stack, Holder<Enchantment> enchantment, int level) {
        EnchantmentHelper.updateEnchantments(stack, enchantments -> enchantments.upgrade(enchantment, level));
    }

    public static void setEnchantments(ItemStack stack, ItemEnchantments enchantments) {
        EnchantmentHelper.setEnchantments(stack, enchantments);
    }

    public static PotionContents potion(ItemStack stack) {
        return stack.getOrDefault(DataComponents.POTION_CONTENTS, PotionContents.EMPTY);
    }

    public static void setPotion(ItemStack stack, Holder<Potion> potion) {
        stack.set(DataComponents.POTION_CONTENTS, potion(stack).withPotion(potion));
    }

    /** 药水本身的效果加自定义效果，和 1.20.1 的 PotionUtils.getMobEffects 一样 */
    public static List<MobEffectInstance> effects(ItemStack stack) {
        List<MobEffectInstance> out = new ArrayList<>();
        potion(stack).forEachEffect(out::add);
        return out;
    }

    public static int potionColor(ItemStack stack) {
        return potion(stack).getColor();
    }

    // 返回值不许改
    @SuppressWarnings("deprecation")
    public static CompoundTag entityData(ItemStack stack) {
        CustomData data = stack.get(DataComponents.ENTITY_DATA);
        return data == null ? new CompoundTag() : data.getUnsafe();
    }

    /** 1.21.1 的实体数据必须带实体类型 id，否则存盘时校验不过 */
    public static void setEntityData(ItemStack stack, CompoundTag tag) {
        CustomData.set(DataComponents.ENTITY_DATA, stack, tag);
    }

    public static int repairCost(ItemStack stack) {
        return stack.getOrDefault(DataComponents.REPAIR_COST, 0);
    }

    public static void setRepairCost(ItemStack stack, int cost) {
        if (cost <= 0) {
            stack.remove(DataComponents.REPAIR_COST);
        } else {
            stack.set(DataComponents.REPAIR_COST, cost);
        }
    }
}
