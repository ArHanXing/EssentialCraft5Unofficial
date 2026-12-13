package com.flameforge.essentialcraft5.shim.items;

import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.util.Mth;
import net.minecraft.world.entity.item.ItemEntity;
import net.minecraft.world.entity.player.Inventory;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.Level;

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
        Level level = player.level();
        if (stack.isEmpty() || level.isClientSide) {
            return;
        }
        // 不走 Inventory.add：创造模式下它把塞不下的余量清零当成收下了。
        Inventory inventory = player.getInventory();
        ItemStack rest = stack.copy();
        for (int pass = 0; pass < 2 && !rest.isEmpty(); pass++) {
            for (int slot = 0; slot < inventory.items.size() && !rest.isEmpty(); slot++) {
                ItemStack present = inventory.items.get(slot);
                if (present.isEmpty() != (pass == 1)
                        || !present.isEmpty() && !ItemStack.isSameItemSameComponents(present, rest)) {
                    continue;
                }
                int moved = Math.min(Math.min(inventory.getMaxStackSize(), rest.getMaxStackSize()) - present.getCount(),
                        rest.getCount());
                if (moved <= 0) {
                    continue;
                }
                if (present.isEmpty()) {
                    inventory.setItem(slot, rest.copyWithCount(moved));
                } else {
                    present.grow(moved);
                }
                rest.shrink(moved);
            }
        }
        if (rest.getCount() != stack.getCount()) {
            inventory.setChanged();
            level.playSound(null, player.getX(), player.getY() + 0.5D, player.getZ(), SoundEvents.ITEM_PICKUP,
                    SoundSource.PLAYERS, 0.2F, ((level.random.nextFloat() - level.random.nextFloat()) * 0.7F + 1.0F) * 2.0F);
            player.containerMenu.broadcastChanges();
        }
        if (!rest.isEmpty()) {
            ItemEntity drop = new ItemEntity(level, player.getX(), player.getY() + 0.5D, player.getZ(), rest);
            drop.setPickUpDelay(40);
            drop.setDeltaMovement(drop.getDeltaMovement().multiply(0D, 1D, 0D));
            level.addFreshEntity(drop);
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
