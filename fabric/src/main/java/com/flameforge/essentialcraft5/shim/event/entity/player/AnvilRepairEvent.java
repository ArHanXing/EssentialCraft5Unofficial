package com.flameforge.essentialcraft5.shim.event.entity.player;

import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;

public class AnvilRepairEvent extends PlayerEvent {
    private final ItemStack left;
    private final ItemStack right;
    private final ItemStack output;
    private float breakChance = 0.12F;

    public AnvilRepairEvent(Player player, ItemStack left, ItemStack right, ItemStack output) {
        super(player);
        this.left = left;
        this.right = right;
        this.output = output;
    }

    public ItemStack getLeft() {
        return left;
    }

    public ItemStack getRight() {
        return right;
    }

    public ItemStack getOutput() {
        return output;
    }

    public float getBreakChance() {
        return breakChance;
    }

    public void setBreakChance(float breakChance) {
        this.breakChance = breakChance;
    }
}
