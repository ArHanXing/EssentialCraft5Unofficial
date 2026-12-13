package com.flameforge.essentialcraft5.shim.common.extensions;

import com.flameforge.essentialcraft5.shim.common.ToolAction;
import com.flameforge.essentialcraft5.shim.common.ToolActions;
import com.flameforge.essentialcraft5.shim.common.capabilities.ICapabilityProvider;
import com.google.common.collect.Multimap;
import net.fabricmc.fabric.api.registry.FuelRegistry;
import net.minecraft.core.BlockPos;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.ListTag;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.ai.attributes.Attribute;
import net.minecraft.world.entity.ai.attributes.AttributeModifier;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.food.FoodProperties;
import net.minecraft.world.item.ElytraItem;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.context.UseOnContext;
import net.minecraft.world.item.crafting.RecipeType;
import net.minecraft.world.item.enchantment.Enchantment;
import net.minecraft.world.item.enchantment.EnchantmentHelper;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.LevelReader;
import net.minecraft.world.level.block.state.BlockState;

import java.util.HashSet;
import java.util.Map;
import java.util.Objects;
import java.util.function.Consumer;

public interface IForgeItem {
    default ICapabilityProvider initCapabilities(ItemStack stack, CompoundTag nbt) {
        return null;
    }

    default boolean canContinueUsing(ItemStack from, ItemStack to) {
        return ItemStack.isSameItem(from, to);
    }

    default boolean isRepairable(ItemStack stack) {
        return stack.isDamageableItem();
    }

    default boolean doesSneakBypassUse(ItemStack stack, LevelReader level, BlockPos pos, Player player) {
        return false;
    }

    default InteractionResult onItemUseFirst(ItemStack stack, UseOnContext context) {
        return InteractionResult.PASS;
    }

    default boolean canPerformAction(ItemStack stack, ToolAction action) {
        return ToolActions.supports((Item) this, action);
    }

    default int getEnchantmentValue(ItemStack stack) {
        return ((Item) this).getEnchantmentValue();
    }

    default boolean canApplyAtEnchantingTable(ItemStack stack, Enchantment enchantment) {
        return enchantment.category.canEnchant(stack.getItem());
    }

    default int getEnchantmentLevel(ItemStack stack, Enchantment enchantment) {
        if (stack.isEmpty()) {
            return 0;
        }
        // 封印过滤前读原始等级，不能绕回物品栈的效果查询。
        ResourceLocation id = EnchantmentHelper.getEnchantmentId(enchantment);
        ListTag tags = stack.getEnchantmentTags();
        for (int i = 0; i < tags.size(); i++) {
            CompoundTag entry = tags.getCompound(i);
            if (id != null && id.equals(EnchantmentHelper.getEnchantmentId(entry))) {
                return EnchantmentHelper.getEnchantmentLevel(entry);
            }
        }
        return 0;
    }

    default Map<Enchantment, Integer> getAllEnchantments(ItemStack stack) {
        return EnchantmentHelper.deserializeEnchantments(stack.getEnchantmentTags());
    }

    default boolean shouldCauseReequipAnimation(ItemStack oldStack, ItemStack newStack, boolean slotChanged) {
        return !oldStack.equals(newStack);
    }

    default boolean shouldCauseBlockBreakReset(ItemStack oldStack, ItemStack newStack) {
        if (!newStack.is(oldStack.getItem())) {
            return true;
        }
        if (!newStack.isDamageableItem() || !oldStack.isDamageableItem()) {
            return !ItemStack.isSameItemSameTags(oldStack, newStack);
        }
        // 经验修补只改变损耗，不能因此重置挖掘进度。
        var before = oldStack.getTag();
        var after = newStack.getTag();
        if (before == null || after == null) {
            return before != after;
        }
        var keys = new HashSet<>(before.getAllKeys());
        keys.addAll(after.getAllKeys());
        keys.remove(ItemStack.TAG_DAMAGE);
        for (var key : keys) {
            if (!Objects.equals(before.get(key), after.get(key))) {
                return true;
            }
        }
        return false;
    }

    default int getMaxStackSize(ItemStack stack) {
        return ((Item) this).getMaxStackSize();
    }

    default boolean isDamageable(ItemStack stack) {
        return ((Item) this).canBeDepleted();
    }

    default <T extends LivingEntity> int damageItem(ItemStack stack, int amount, T entity, Consumer<T> onBroken) {
        return amount;
    }

    default boolean canElytraFly(ItemStack stack, LivingEntity entity) {
        return this instanceof ElytraItem && ElytraItem.isFlyEnabled(stack);
    }

    default boolean onDroppedByPlayer(ItemStack stack, Player player) {
        return true;
    }

    default FoodProperties getFoodProperties(ItemStack stack, LivingEntity entity) {
        return ((Item) this).getFoodProperties();
    }

    default int getBurnTime(ItemStack stack, RecipeType<?> recipeType) {
        Integer ticks = FuelRegistry.INSTANCE.get((Item) this);
        return ticks == null ? 0 : ticks;
    }

    default boolean hasCraftingRemainingItem(ItemStack stack) {
        return ((Item) this).hasCraftingRemainingItem() || !getCraftingRemainingItem(stack).isEmpty();
    }

    default ItemStack getCraftingRemainingItem(ItemStack stack) {
        return ((Item) this).getRecipeRemainder(stack);
    }

    default int getEntityLifespan(ItemStack stack, Level level) {
        return 6000;
    }

    default boolean isCorrectToolForDrops(ItemStack stack, BlockState state) {
        return ((Item) this).isCorrectToolForDrops(state);
    }

    default Multimap<Attribute, AttributeModifier> getAttributeModifiers(EquipmentSlot slot, ItemStack stack) {
        return ((Item) this).getDefaultAttributeModifiers(slot);
    }

    default String getArmorTexture(ItemStack stack, Entity entity, EquipmentSlot slot, String type) {
        return null;
    }
}
