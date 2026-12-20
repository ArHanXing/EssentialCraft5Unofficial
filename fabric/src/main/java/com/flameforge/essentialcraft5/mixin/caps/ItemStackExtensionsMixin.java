package com.flameforge.essentialcraft5.mixin.caps;

import com.flameforge.essentialcraft5.shim.common.extensions.IItemStackExtension;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.context.UseOnContext;
import net.minecraft.world.item.crafting.RecipeType;
import org.spongepowered.asm.mixin.Mixin;

@Mixin(ItemStack.class)
abstract class ItemStackExtensionsMixin implements IItemStackExtension {
    // getEnchantmentLevel 已由 ItemStackSealMixin 实现，不能绕开封印判定。
    @Override
    public int getBurnTime(RecipeType<?> recipeType) {
        return IItemStackExtension.super.getBurnTime(recipeType);
    }

    @Override
    public InteractionResult onItemUseFirst(UseOnContext context) {
        return IItemStackExtension.super.onItemUseFirst(context);
    }

    @Override
    public boolean onDroppedByPlayer(Player player) {
        return IItemStackExtension.super.onDroppedByPlayer(player);
    }
}
