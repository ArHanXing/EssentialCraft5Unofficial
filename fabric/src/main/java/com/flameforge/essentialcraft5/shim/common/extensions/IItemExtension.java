package com.flameforge.essentialcraft5.shim.common.extensions;

import com.flameforge.essentialcraft5.shim.common.ItemAbilities;
import com.flameforge.essentialcraft5.shim.common.ItemAbility;
import net.fabricmc.fabric.api.registry.FuelRegistry;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Holder;
import net.minecraft.core.HolderLookup;
import net.minecraft.core.component.DataComponents;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.food.FoodProperties;
import net.minecraft.world.item.ArmorMaterial;
import net.minecraft.world.item.ElytraItem;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.item.component.ItemAttributeModifiers;
import net.minecraft.world.item.context.UseOnContext;
import net.minecraft.world.item.crafting.RecipeType;
import net.minecraft.world.item.enchantment.Enchantment;
import net.minecraft.world.item.enchantment.ItemEnchantments;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.LevelReader;

import java.util.HashSet;
import java.util.Objects;
import java.util.function.Consumer;

public interface IItemExtension {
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

    default ItemAttributeModifiers getDefaultAttributeModifiers(ItemStack stack) {
        return ((Item) this).getDefaultAttributeModifiers();
    }

    default ResourceLocation getArmorTexture(ItemStack stack, Entity entity, EquipmentSlot slot,
                                             ArmorMaterial.Layer layer, boolean innerModel) {
        return layer.texture(innerModel);
    }

    default boolean canPerformAction(ItemStack stack, ItemAbility action) {
        return ItemAbilities.supports((Item) this, action);
    }

    default int getEnchantmentValue(ItemStack stack) {
        return ((Item) this).getEnchantmentValue();
    }

    default boolean supportsEnchantment(ItemStack stack, Holder<Enchantment> enchantment) {
        return stack.is(Items.ENCHANTED_BOOK) || enchantment.value().isSupportedItem(stack);
    }

    default boolean isPrimaryItemFor(ItemStack stack, Holder<Enchantment> enchantment) {
        if (stack.is(Items.BOOK)) {
            return true;
        }
        var primary = enchantment.value().definition().primaryItems();
        return supportsEnchantment(stack, enchantment) && (primary.isEmpty() || stack.is(primary.get()));
    }

    default int getEnchantmentLevel(ItemStack stack, Holder<Enchantment> enchantment) {
        return stack.getTagEnchantments().getLevel(enchantment);
    }

    default ItemEnchantments getAllEnchantments(ItemStack stack, HolderLookup.RegistryLookup<Enchantment> lookup) {
        return stack.getTagEnchantments();
    }

    default boolean shouldCauseReequipAnimation(ItemStack oldStack, ItemStack newStack, boolean slotChanged) {
        return !oldStack.equals(newStack);
    }

    default boolean shouldCauseBlockBreakReset(ItemStack oldStack, ItemStack newStack) {
        if (!newStack.is(oldStack.getItem())) {
            return true;
        }
        if (!newStack.isDamageableItem() || !oldStack.isDamageableItem()) {
            return !ItemStack.isSameItemSameComponents(oldStack, newStack);
        }
        // 经验修补只改变损耗，不能因此重置挖掘进度。
        var before = oldStack.getComponents();
        var after = newStack.getComponents();
        if (before.isEmpty() || after.isEmpty()) {
            return before.isEmpty() != after.isEmpty();
        }
        var keys = new HashSet<>(before.keySet());
        keys.addAll(after.keySet());
        keys.remove(DataComponents.DAMAGE);
        for (var key : keys) {
            if (!Objects.equals(before.get(key), after.get(key))) {
                return true;
            }
        }
        return false;
    }

    default int getMaxStackSize(ItemStack stack) {
        return stack.getOrDefault(DataComponents.MAX_STACK_SIZE, 1);
    }

    default boolean isDamageable(ItemStack stack) {
        return stack.has(DataComponents.MAX_DAMAGE);
    }

    default <T extends LivingEntity> int damageItem(ItemStack stack, int amount, T entity, Consumer<Item> onBroken) {
        return amount;
    }

    default boolean canElytraFly(ItemStack stack, LivingEntity entity) {
        return this instanceof ElytraItem && ElytraItem.isFlyEnabled(stack);
    }

    default boolean onDroppedByPlayer(ItemStack stack, Player player) {
        return true;
    }

    default FoodProperties getFoodProperties(ItemStack stack, LivingEntity entity) {
        return stack.get(DataComponents.FOOD);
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
}
