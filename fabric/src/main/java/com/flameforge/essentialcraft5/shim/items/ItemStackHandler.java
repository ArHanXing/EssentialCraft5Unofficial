package com.flameforge.essentialcraft5.shim.items;

import com.flameforge.essentialcraft5.shim.core.transfer.TransferScope;
import net.fabricmc.fabric.api.transfer.v1.transaction.TransactionContext;
import net.fabricmc.fabric.api.transfer.v1.transaction.base.SnapshotParticipant;
import net.minecraft.core.HolderLookup;
import net.minecraft.core.NonNullList;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.ListTag;
import net.minecraft.nbt.Tag;
import net.minecraft.world.item.ItemStack;

public class ItemStackHandler implements IItemHandlerModifiable {
    protected NonNullList<ItemStack> stacks;
    private Backup backup;

    private final class Backup extends SnapshotParticipant<NonNullList<ItemStack>> {
        @Override
        protected NonNullList<ItemStack> createSnapshot() {
            NonNullList<ItemStack> saved = NonNullList.withSize(getSlots(), ItemStack.EMPTY);
            for (int i = 0; i < getSlots(); i++) {
                saved.set(i, stacks.get(i).copy());
            }
            return saved;
        }

        @Override
        protected void readSnapshot(NonNullList<ItemStack> saved) {
            stacks = saved;
        }
    }

    private void beforeChange() {
        TransactionContext transaction = TransferScope.current();
        if (transaction != null) {
            if (backup == null) {
                backup = new Backup();
            }
            backup.updateSnapshots(transaction);
        }
    }

    public ItemStackHandler(int size) {
        stacks = NonNullList.withSize(size, ItemStack.EMPTY);
    }

    @Override
    public int getSlots() {
        return stacks.size();
    }

    @Override
    public ItemStack getStackInSlot(int slot) {
        return stacks.get(slot);
    }

    @Override
    public void setStackInSlot(int slot, ItemStack stack) {
        beforeChange();
        stacks.set(slot, stack);
        TransferScope.afterSlotChange(this, slot, () -> onContentsChanged(slot));
    }

    @Override
    public ItemStack insertItem(int slot, ItemStack stack, boolean simulate) {
        if (stack.isEmpty() || !isItemValid(slot, stack)) {
            return stack;
        }
        ItemStack current = stacks.get(slot);
        if (!current.isEmpty() && !ItemHandlerHelper.canItemStacksStack(current, stack)) {
            return stack;
        }
        int room = Math.min(getSlotLimit(slot), stack.getMaxStackSize()) - current.getCount();
        int accepted = Math.min(room, stack.getCount());
        if (accepted <= 0) {
            return stack;
        }
        if (!simulate) {
            beforeChange();
            if (current.isEmpty()) {
                stacks.set(slot, stack.copyWithCount(accepted));
            } else {
                stacks.set(slot, current.copyWithCount(current.getCount() + accepted));
            }
            TransferScope.afterSlotChange(this, slot, () -> onContentsChanged(slot));
        }
        return accepted == stack.getCount() ? ItemStack.EMPTY : stack.copyWithCount(stack.getCount() - accepted);
    }

    @Override
    public ItemStack extractItem(int slot, int amount, boolean simulate) {
        ItemStack current = stacks.get(slot);
        if (current.isEmpty() || amount <= 0) {
            return ItemStack.EMPTY;
        }
        int taken = Math.min(Math.min(current.getMaxStackSize(), amount), current.getCount());
        ItemStack result = current.copyWithCount(taken);
        if (!simulate) {
            beforeChange();
            stacks.set(slot, taken == current.getCount() ? ItemStack.EMPTY : current.copyWithCount(current.getCount() - taken));
            TransferScope.afterSlotChange(this, slot, () -> onContentsChanged(slot));
        }
        return result;
    }

    @Override
    public int getSlotLimit(int slot) {
        return 64;
    }

    @Override
    public boolean isItemValid(int slot, ItemStack stack) {
        return true;
    }

    public CompoundTag serializeNBT(HolderLookup.Provider provider) {
        CompoundTag data = new CompoundTag();
        data.putInt("Size", getSlots());
        ListTag items = new ListTag();
        for (int slot = 0; slot < getSlots(); slot++) {
            ItemStack stack = stacks.get(slot);
            if (!stack.isEmpty()) {
                CompoundTag item = new CompoundTag();
                item.putInt("Slot", slot);
                items.add(stack.save(provider, item));
            }
        }
        data.put("Items", items);
        return data;
    }

    public void deserializeNBT(HolderLookup.Provider provider, CompoundTag data) {
        int size = data.contains("Size", Tag.TAG_INT) ? data.getInt("Size") : getSlots();
        NonNullList<ItemStack> loaded = NonNullList.withSize(size, ItemStack.EMPTY);
        ListTag items = data.getList("Items", Tag.TAG_COMPOUND);
        for (int i = 0; i < items.size(); i++) {
            CompoundTag item = items.getCompound(i);
            int slot = item.getInt("Slot");
            if (slot >= 0 && slot < size) {
                ItemStack.parse(provider, item).ifPresent(stack -> loaded.set(slot, stack));
            }
        }
        stacks = loaded;
        onLoad();
    }

    protected void onContentsChanged(int slot) {
    }

    protected void onLoad() {
    }
}
