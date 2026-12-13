package com.flameforge.essentialcraft5.shim.event;

import com.flameforge.essentialcraft5.shim.eventbus.api.Cancelable;
import com.flameforge.essentialcraft5.shim.eventbus.api.Event;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;

@Cancelable
public class AnvilUpdateEvent extends Event {
    private final ItemStack left;
    private final ItemStack right;
    private final String name;
    private final Player player;
    private ItemStack output = ItemStack.EMPTY;
    private int cost;
    private int materialCost;

    public AnvilUpdateEvent(ItemStack left, ItemStack right, String name, int cost, Player player) {
        this.left = left;
        this.right = right;
        this.name = name;
        this.cost = cost;
        this.player = player;
    }

    public ItemStack getLeft() {
        return left;
    }

    public ItemStack getRight() {
        return right;
    }

    public String getName() {
        return name;
    }

    public Player getPlayer() {
        return player;
    }

    public ItemStack getOutput() {
        return output;
    }

    public void setOutput(ItemStack output) {
        this.output = output;
    }

    public int getCost() {
        return cost;
    }

    public void setCost(int cost) {
        this.cost = cost;
    }

    public int getMaterialCost() {
        return materialCost;
    }

    public void setMaterialCost(int materialCost) {
        this.materialCost = materialCost;
    }
}
