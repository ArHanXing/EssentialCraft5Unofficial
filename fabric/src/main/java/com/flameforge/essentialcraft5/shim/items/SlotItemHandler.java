package com.flameforge.essentialcraft5.shim.items;

import com.mojang.datafixers.util.Pair;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.SimpleContainer;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.inventory.Slot;
import net.minecraft.world.item.ItemStack;

public class SlotItemHandler extends Slot {
    private static final SimpleContainer EMPTY = new SimpleContainer(0);
    private final IItemHandler handler;
    private final int slot;

    public SlotItemHandler(IItemHandler handler, int index, int x, int y) {
        super(EMPTY, index, x, y);
        this.handler = handler;
        this.slot = index;
    }

    private Pair<ResourceLocation, ResourceLocation> background;

    public void setBackground(ResourceLocation atlas, ResourceLocation sprite) {
        background = Pair.of(atlas, sprite);
    }

    @Override
    public Pair<ResourceLocation, ResourceLocation> getNoItemIcon() {
        return background;
    }

    public IItemHandler getItemHandler() {
        return handler;
    }

    @Override
    public ItemStack getItem() {
        return handler.getStackInSlot(slot);
    }

    @Override
    public void set(ItemStack stack) {
        ((IItemHandlerModifiable) handler).setStackInSlot(slot, stack);
    }

    @Override
    public void setChanged() {
        if (handler instanceof ItemStackHandler inventory) {
            inventory.onContentsChanged(slot);
        }
    }

    @Override
    public boolean mayPlace(ItemStack stack) {
        return !stack.isEmpty() && handler.isItemValid(slot, stack);
    }

    @Override
    public boolean mayPickup(Player player) {
        return !handler.extractItem(slot, 1, true).isEmpty();
    }

    @Override
    public ItemStack remove(int amount) {
        return handler.extractItem(slot, amount, false);
    }

    @Override
    public int getMaxStackSize() {
        return handler.getSlotLimit(slot);
    }

    @Override
    public int getMaxStackSize(ItemStack stack) {
        return Math.min(getMaxStackSize(), stack.getMaxStackSize());
    }
}
