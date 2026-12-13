package com.flameforge.essentialcraft5.item.module;

import net.minecraft.ChatFormatting;
import net.minecraft.network.chat.Component;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.TooltipFlag;
import org.jetbrains.annotations.Nullable;

import java.util.List;

public class BlankModuleItem extends Item {

    public static final String KEY_DESC = "tooltip.essentialcraft5.blank_module";

    public BlankModuleItem(Properties properties) {
        super(properties);
    }

    @Override
    public void appendHoverText(ItemStack stack, Item.TooltipContext context, List<Component> tooltip, TooltipFlag flag) {
        super.appendHoverText(stack, context, tooltip, flag);
        tooltip.add(Component.translatable(KEY_DESC).withStyle(ChatFormatting.GRAY, ChatFormatting.ITALIC));
    }
}
