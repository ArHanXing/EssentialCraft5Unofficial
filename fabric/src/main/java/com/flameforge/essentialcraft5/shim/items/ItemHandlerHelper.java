package com.flameforge.essentialcraft5.shim.items;

import net.minecraft.util.Mth;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;

public final class ItemHandlerHelper {
    private ItemHandlerHelper() {
    }

    public static boolean canItemStacksStack(ItemStack left, ItemStack right) {
        return !left.isEmpty() && !right.isEmpty() && ItemStack.isSameItemSameComponents(left, right);
    }

    public static ItemStack insertItem(IItemHandler destination, ItemStack input, boolean simulate) {
        ItemStack rest = input;
        if (destination != null) {
            for (int i = 0; i < destination.getSlots() && !rest.isEmpty(); i++) {
                rest = destination.insertItem(i, rest, simulate);
            }
        }
        return rest;
    }

    public static ItemStack insertItemStacked(IItemHandler destination, ItemStack input, boolean simulate) {
        if (destination == null || input.isEmpty() || !input.isStackable()) {
            return insertItem(destination, input, simulate);
        }
        ItemStack rest = input;
        // 模拟放入时处理器不变，第二遍只能看空格，不能再次占用第一遍算过的空间。
        for (int i = 0; i < destination.getSlots() && !rest.isEmpty(); i++) {
            if (canItemStacksStack(destination.getStackInSlot(i), rest)) {
                rest = destination.insertItem(i, rest, simulate);
            }
        }
        for (int i = 0; i < destination.getSlots() && !rest.isEmpty(); i++) {
            if (destination.getStackInSlot(i).isEmpty()) {
                rest = destination.insertItem(i, rest, simulate);
            }
        }
        return rest;
    }

    public static void giveItemToPlayer(Player player, ItemStack stack) {
        if (stack.isEmpty() || player.level().isClientSide) {
            return;
        }
        ItemStack rest = stack.copy();
        player.getInventory().add(rest);
        if (!rest.isEmpty()) {
            var dropped = player.drop(rest, false);
            if (dropped != null) {
                dropped.setNoPickUpDelay();
                dropped.setTarget(player.getUUID());
            }
        }
    }

    public static int calcRedstoneFromInventory(IItemHandler handler) {
        if (handler == null || handler.getSlots() == 0) {
            return 0;
        }
        float fullness = 0;
        for (int i = 0; i < handler.getSlots(); i++) {
            ItemStack stack = handler.getStackInSlot(i);
            int max = Math.min(stack.getMaxStackSize(), handler.getSlotLimit(i));
            if (!stack.isEmpty() && max > 0) {
                fullness += (float) stack.getCount() / max;
            }
        }
        return fullness <= 0 ? 0 : 1 + Mth.floor(14 * fullness / handler.getSlots());
    }
}
