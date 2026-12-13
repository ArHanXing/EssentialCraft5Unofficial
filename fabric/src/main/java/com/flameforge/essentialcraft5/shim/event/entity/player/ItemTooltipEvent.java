package com.flameforge.essentialcraft5.shim.event.entity.player;

import java.util.List;

import net.minecraft.network.chat.Component;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.TooltipFlag;

public class ItemTooltipEvent extends PlayerEvent {
    private final ItemStack stack;
    private final List<Component> tooltip;
    private final TooltipFlag flags;
    private final Item.TooltipContext context;

    public ItemTooltipEvent(ItemStack stack, Player player, List<Component> tooltip, TooltipFlag flags, Item.TooltipContext context) {
        super(player);
        this.stack = stack;
        this.tooltip = tooltip;
        this.flags = flags;
        this.context = context;
    }

    public ItemStack getItemStack() {
        return stack;
    }

    public List<Component> getToolTip() {
        return tooltip;
    }

    public Item.TooltipContext getContext() {
        return context;
    }

    public TooltipFlag getFlags() {
        return flags;
    }
}
