package com.flameforge.essentialcraft5.item;

import net.minecraft.ChatFormatting;
import net.minecraft.network.chat.Component;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.TooltipFlag;
import org.jetbrains.annotations.Nullable;

import java.util.List;

// 原作 setMaxDamage(256 × 6)，耐久 1536；出生点保护检查在一阶里，两阶共用
public class MRUMoverT2Item extends MRUMoverItem {

    public MRUMoverT2Item(Properties properties) {
        super(properties);
    }

    @Override
    public void appendHoverText(ItemStack stack, Item.TooltipContext context, List<Component> tooltip, TooltipFlag flag) {
        super.appendHoverText(stack, context, tooltip, flag);
        tooltip.add(Component.translatable("tooltip.essentialcraft5.mru_vision.held").withStyle(ChatFormatting.DARK_AQUA));
    }
}
