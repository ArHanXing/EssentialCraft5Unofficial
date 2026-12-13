package com.flameforge.essentialcraft5.shim.event.entity.player;

import java.util.List;

import net.minecraft.network.chat.Component;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.TooltipFlag;

public class ItemTooltipEvent extends PlayerEvent {
    private final ItemStack stack;
    private final List<Component> tooltip;
    private final TooltipFlag flags;

    public ItemTooltipEvent(ItemStack stack, Player player, List<Component> tooltip, TooltipFlag flags) {
        super(player);
        this.stack = stack;
        this.tooltip = tooltip;
        this.flags = flags;
    }

    public ItemStack getItemStack() {
        return stack;
    }

    public List<Component> getToolTip() {
        return tooltip;
    }

    public TooltipFlag getFlags() {
        return flags;
    }
}
