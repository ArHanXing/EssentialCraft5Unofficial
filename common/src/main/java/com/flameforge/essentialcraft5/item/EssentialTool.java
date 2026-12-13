package com.flameforge.essentialcraft5.item;

import com.flameforge.essentialcraft5.api.ECCapabilities;
import com.flameforge.essentialcraft5.api.IMRUHandlerItem;
import com.flameforge.essentialcraft5.registry.ECEssentialTools;
import net.minecraft.ChatFormatting;
import net.minecraft.network.chat.Component;
import net.minecraft.tags.TagKey;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.block.Block;

import java.util.List;

// 两件分别继承 PickaxeItem / AxeItem，没法共用父类，覆盖原版的方法各写一遍、都转调这里。
// 快速挖只看工具自己存的 MRU：客户端看不到身上别的储存物品的电，两端要算出同一个速度（同魔力挖掘器）。
// 付不起时中心那格照原版规则挖掉、不扣、不连带。
public interface EssentialTool {

    int mruCost();

    TagKey<Block> effectiveBlocks();

    static int storedMRU(ItemStack stack) {
        return stack.getCapability(ECCapabilities.MRU_ITEM).map(IMRUHandlerItem::getMRU).orElse(0);
    }

    static boolean isCharged(ItemStack stack) {
        return stack.getItem() instanceof EssentialTool tool && storedMRU(stack) >= tool.mruCost();
    }

    static int capacity() {
        return ECEssentialTools.Config.values().maxMru();
    }

    static void appendTooltip(ItemStack stack, List<Component> tooltip, String prefix) {
        stack.getCapability(ECCapabilities.MRU_ITEM).ifPresent(handler ->
                tooltip.add(Component.translatable("tooltip.essentialcraft5.mru", handler.getMRU(), handler.getMaxMRU())
                        .withStyle(ChatFormatting.GRAY)));
        int cost = stack.getItem() instanceof EssentialTool tool ? tool.mruCost() : 0;
        tooltip.add(Component.translatable(prefix + ".cost", cost).withStyle(ChatFormatting.DARK_GRAY));
        tooltip.add(Component.translatable(prefix + ".area").withStyle(ChatFormatting.DARK_GRAY));
        tooltip.add(Component.translatable(prefix + ".sneak").withStyle(ChatFormatting.DARK_GRAY));
        if (!isCharged(stack)) {
            tooltip.add(Component.translatable("tooltip.essentialcraft5.essential_tools.slow", cost).withStyle(ChatFormatting.RED));
        }
    }

    static ItemStack full(Item item) {
        ItemStack full = new ItemStack(item);
        full.getCapability(ECCapabilities.MRU_ITEM).ifPresent(handler -> handler.setMRU(handler.getMaxMRU()));
        return full;
    }

    static ItemStack withMRU(Item item, int mru) {
        ItemStack stack = new ItemStack(item);
        stack.getCapability(ECCapabilities.MRU_ITEM).ifPresent(handler -> handler.setMRU(mru));
        return stack;
    }
}
