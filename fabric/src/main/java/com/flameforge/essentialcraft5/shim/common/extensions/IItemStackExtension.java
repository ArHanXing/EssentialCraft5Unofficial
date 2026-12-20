package com.flameforge.essentialcraft5.shim.common.extensions;

import com.flameforge.essentialcraft5.shim.capabilities.ItemCapability;
import com.flameforge.essentialcraft5.shim.common.ItemAbility;
import com.flameforge.essentialcraft5.shim.core.interaction.InteractionFrame;
import com.flameforge.essentialcraft5.shim.event.EventHooks;
import net.minecraft.core.Holder;
import net.minecraft.core.HolderLookup;
import net.minecraft.core.component.DataComponents;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.food.FoodProperties;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.component.ItemAttributeModifiers;
import net.minecraft.world.item.context.UseOnContext;
import net.minecraft.world.item.crafting.RecipeType;
import net.minecraft.world.item.enchantment.Enchantment;
import net.minecraft.world.item.enchantment.ItemEnchantments;
import net.minecraft.world.level.Level;

public interface IItemStackExtension {
    default <T, C> T getCapability(ItemCapability<T, C> capability, C context) {
        return capability.getCapability((ItemStack) this, context);
    }

    default <T> T getCapability(ItemCapability<T, Void> capability) {
        return getCapability(capability, null);
    }

    default boolean isRepairable() {
        ItemStack stack = (ItemStack) this;
        return stack.getItem().isRepairable(stack);
    }

    default InteractionResult onItemUseFirst(UseOnContext context) {
        return InteractionFrame.useFirst((ItemStack) this, context);
    }

    default ItemAttributeModifiers getAttributeModifiers() {
        return InteractionFrame.attributes((ItemStack) this);
    }

    default boolean canPerformAction(ItemAbility action) {
        ItemStack stack = (ItemStack) this;
        return stack.getItem().canPerformAction(stack, action);
    }

    default int getEnchantmentValue() {
        ItemStack stack = (ItemStack) this;
        return stack.getItem().getEnchantmentValue(stack);
    }

    default boolean supportsEnchantment(Holder<Enchantment> enchantment) {
        ItemStack stack = (ItemStack) this;
        return stack.getItem().supportsEnchantment(stack, enchantment);
    }

    default boolean isPrimaryItemFor(Holder<Enchantment> enchantment) {
        ItemStack stack = (ItemStack) this;
        return stack.getItem().isPrimaryItemFor(stack, enchantment);
    }

    default ItemEnchantments getTagEnchantments() {
        return ((ItemStack) this).getOrDefault(DataComponents.ENCHANTMENTS, ItemEnchantments.EMPTY);
    }

    default int getEnchantmentLevel(Holder<Enchantment> enchantment) {
        ItemStack stack = (ItemStack) this;
        int level = stack.getItem().getEnchantmentLevel(stack, enchantment);
        return EventHooks.getEnchantmentLevelSpecific(level, stack, enchantment);
    }

    default ItemEnchantments getAllEnchantments(HolderLookup.RegistryLookup<Enchantment> lookup) {
        ItemStack stack = (ItemStack) this;
        var enchantments = stack.getItem().getAllEnchantments(stack, lookup);
        return EventHooks.getAllEnchantmentLevels(enchantments, stack, lookup);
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
        if (stack.isEmpty()) {
            return 0;
        }
        int ticks = stack.getItem().getBurnTime(stack, recipeType);
        if (ticks < 0) {
            throw new IllegalStateException("Stack of item " + BuiltInRegistries.ITEM.getKey(stack.getItem())
                    + " has a negative burn time");
        }
        return ticks;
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

    default boolean isComponentsPatchEmpty() {
        return ((ItemStack) this).getComponentsPatch().isEmpty();
    }
}
