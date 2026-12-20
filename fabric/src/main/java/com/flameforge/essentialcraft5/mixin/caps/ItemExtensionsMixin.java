package com.flameforge.essentialcraft5.mixin.caps;

import com.flameforge.essentialcraft5.shim.common.extensions.IItemExtension;
import net.minecraft.core.Holder;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.food.FoodProperties;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.context.UseOnContext;
import net.minecraft.world.item.crafting.RecipeType;
import net.minecraft.world.item.enchantment.Enchantment;
import org.spongepowered.asm.mixin.Mixin;

@Mixin(Item.class)
abstract class ItemExtensionsMixin implements IItemExtension {
    // 其他扩展接口也会提供这些默认方法。由 Item 消除歧义，仍允许具体物品覆写。
    @Override
    public boolean shouldCauseReequipAnimation(ItemStack oldStack, ItemStack newStack, boolean slotChanged) {
        return IItemExtension.super.shouldCauseReequipAnimation(oldStack, newStack, slotChanged);
    }

    @Override
    public int getEnchantmentLevel(ItemStack stack, Holder<Enchantment> enchantment) {
        return IItemExtension.super.getEnchantmentLevel(stack, enchantment);
    }

    @Override
    public int getBurnTime(ItemStack stack, RecipeType<?> recipeType) {
        return IItemExtension.super.getBurnTime(stack, recipeType);
    }

    @Override
    public InteractionResult onItemUseFirst(ItemStack stack, UseOnContext context) {
        return IItemExtension.super.onItemUseFirst(stack, context);
    }

    @Override
    public FoodProperties getFoodProperties(ItemStack stack, LivingEntity entity) {
        return IItemExtension.super.getFoodProperties(stack, entity);
    }

    @Override
    public boolean onDroppedByPlayer(ItemStack stack, Player player) {
        return IItemExtension.super.onDroppedByPlayer(stack, player);
    }
}
