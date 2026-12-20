package com.flameforge.essentialcraft5.mixin.caps;

import com.flameforge.essentialcraft5.shim.common.extensions.IForgeItem;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.context.UseOnContext;
import org.spongepowered.asm.mixin.Mixin;

@Mixin(Item.class)
abstract class ItemExtensionsMixin implements IForgeItem {
    // 多个接口提供同名默认方法时，由物品类消除歧义，子类仍能覆写。
    @Override
    public InteractionResult onItemUseFirst(ItemStack stack, UseOnContext context) {
        return IForgeItem.super.onItemUseFirst(stack, context);
    }

    @Override
    public boolean onDroppedByPlayer(ItemStack stack, Player player) {
        return IForgeItem.super.onDroppedByPlayer(stack, player);
    }
}
