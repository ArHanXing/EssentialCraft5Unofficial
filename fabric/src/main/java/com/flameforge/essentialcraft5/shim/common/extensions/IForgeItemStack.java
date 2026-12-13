package com.flameforge.essentialcraft5.shim.common.extensions;

import com.flameforge.essentialcraft5.shim.common.ToolAction;
import com.flameforge.essentialcraft5.shim.core.world.InteractionFrame;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.food.FoodProperties;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.context.UseOnContext;
import net.minecraft.world.item.crafting.RecipeType;
import net.minecraft.world.item.enchantment.Enchantment;
import net.minecraft.world.level.Level;

import java.util.Map;

public interface IForgeItemStack {
    default boolean isRepairable() {
        ItemStack stack = (ItemStack) this;
        return stack.getItem().isRepairable(stack);
    }

    default InteractionResult onItemUseFirst(UseOnContext context) {
        return InteractionFrame.useFirst((ItemStack) this, context);
    }

    default boolean canPerformAction(ToolAction action) {
        ItemStack stack = (ItemStack) this;
        return !stack.isEmpty() && stack.getItem().canPerformAction(stack, action);
    }

    default int getEnchantmentValue() {
        ItemStack stack = (ItemStack) this;
        return stack.getItem().getEnchantmentValue(stack);
    }

    default boolean canApplyAtEnchantingTable(Enchantment enchantment) {
        ItemStack stack = (ItemStack) this;
        return stack.getItem().canApplyAtEnchantingTable(stack, enchantment);
    }

    default int getEnchantmentLevel(Enchantment enchantment) {
        ItemStack stack = (ItemStack) this;
        return stack.getItem().getEnchantmentLevel(stack, enchantment);
    }

    default Map<Enchantment, Integer> getAllEnchantments() {
        ItemStack stack = (ItemStack) this;
        return stack.getItem().getAllEnchantments(stack);
    }

    default boolean shouldCauseBlockBreakReset(ItemStack replacement) {
        ItemStack stack = (ItemStack) this;
        return stack.getItem().shouldCauseBlockBreakReset(stack, replacement);
    }

    default boolean onDroppedByPlayer(Player player) {
        ItemStack stack = (ItemStack) this;
        return stack.getItem().onDroppedByPlayer(stack, player);
    }

    default boolean canElytraFly(LivingEntity entity) {
        ItemStack stack = (ItemStack) this;
        return stack.getItem().canElytraFly(stack, entity);
    }

    default FoodProperties getFoodProperties(LivingEntity entity) {
        ItemStack stack = (ItemStack) this;
        return stack.getItem().getFoodProperties(stack, entity);
    }

    default int getBurnTime(RecipeType<?> recipeType) {
        ItemStack stack = (ItemStack) this;
        return stack.isEmpty() ? 0 : stack.getItem().getBurnTime(stack, recipeType);
    }

    default boolean hasCraftingRemainingItem() {
        ItemStack stack = (ItemStack) this;
        return stack.getItem().hasCraftingRemainingItem(stack);
    }

    default ItemStack getCraftingRemainingItem() {
        ItemStack stack = (ItemStack) this;
        return stack.getItem().getCraftingRemainingItem(stack);
    }

    default int getEntityLifespan(Level level) {
        ItemStack stack = (ItemStack) this;
        return stack.getItem().getEntityLifespan(stack, level);
    }

    default CompoundTag serializeNBT() {
        return ((ItemStack) this).save(new CompoundTag());
    }
}
