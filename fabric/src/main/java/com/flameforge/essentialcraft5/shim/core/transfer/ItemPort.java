package com.flameforge.essentialcraft5.shim.core.transfer;

import com.flameforge.essentialcraft5.shim.items.IItemHandler;
import net.fabricmc.fabric.api.transfer.v1.item.ItemVariant;
import net.fabricmc.fabric.api.transfer.v1.storage.SlottedStorage;
import net.fabricmc.fabric.api.transfer.v1.storage.StoragePreconditions;
import net.fabricmc.fabric.api.transfer.v1.storage.StorageView;
import net.fabricmc.fabric.api.transfer.v1.storage.base.SingleSlotStorage;
import net.fabricmc.fabric.api.transfer.v1.transaction.TransactionContext;
import net.minecraft.world.item.ItemStack;

import java.util.ArrayList;
import java.util.Iterator;
import java.util.List;
import java.util.function.BooleanSupplier;

public final class ItemPort implements SlottedStorage<ItemVariant> {
    private final IItemHandler handler;
    private final BooleanSupplier available;
    private final List<Cell> slots;
    private final List<StorageView<ItemVariant>> views;

    public ItemPort(IItemHandler handler, BooleanSupplier available) {
        this.handler = handler;
        this.available = available;
        slots = new ArrayList<>(handler.getSlots());
        for (int i = 0; i < handler.getSlots(); i++) {
            slots.add(new Cell(i));
        }
        views = List.copyOf(slots);
    }

    @Override
    public Iterator<StorageView<ItemVariant>> iterator() {
        return views.iterator();
    }

    @Override
    public int getSlotCount() {
        return slots.size();
    }

    @Override
    public SingleSlotStorage<ItemVariant> getSlot(int index) {
        return slots.get(index);
    }

    @Override
    public long insert(ItemVariant resource, long amount, TransactionContext tx) {
        StoragePreconditions.notBlankNotNegative(resource, amount);
        long remaining = amount;
        for (int pass = 0; pass < 2; pass++) {
            for (Cell slot : slots) {
                if (remaining == 0) {
                    return amount;
                }
                if (slot.isResourceBlank() == (pass == 1)) {
                    remaining -= slot.insert(resource, remaining, tx);
                }
            }
        }
        return amount - remaining;
    }

    @Override
    public long extract(ItemVariant resource, long amount, TransactionContext tx) {
        StoragePreconditions.notBlankNotNegative(resource, amount);
        long remaining = amount;
        for (Cell slot : slots) {
            if (remaining == 0) {
                break;
            }
            remaining -= slot.extract(resource, remaining, tx);
        }
        return amount - remaining;
    }

    private final class Cell implements SingleSlotStorage<ItemVariant> {
        private final int slot;

        private Cell(int slot) {
            this.slot = slot;
        }

        private ItemStack stack() {
            return available.getAsBoolean() ? handler.getStackInSlot(slot) : ItemStack.EMPTY;
        }

        @Override
        public long insert(ItemVariant resource, long amount, TransactionContext tx) {
            StoragePreconditions.notBlankNotNegative(resource, amount);
            if (amount == 0 || !available.getAsBoolean()) {
                return 0;
            }
            int offered = (int) Math.min(amount, handler.getSlotLimit(slot));
            return TransferScope.run(tx, () -> offered - handler.insertItem(slot, resource.toStack(offered), false).getCount());
        }

        @Override
        public long extract(ItemVariant resource, long amount, TransactionContext tx) {
            StoragePreconditions.notBlankNotNegative(resource, amount);
            if (amount == 0 || !resource.matches(stack())) {
                return 0;
            }
            int requested = (int) Math.min(amount, Integer.MAX_VALUE);
            return TransferScope.run(tx, () -> handler.extractItem(slot, requested, false).getCount());
        }

        @Override
        public boolean isResourceBlank() {
            return stack().isEmpty();
        }

        @Override
        public ItemVariant getResource() {
            return ItemVariant.of(stack());
        }

        @Override
        public long getAmount() {
            return stack().getCount();
        }

        @Override
        public long getCapacity() {
            ItemStack current = stack();
            return current.isEmpty() ? handler.getSlotLimit(slot)
                    : Math.min(handler.getSlotLimit(slot), current.getMaxStackSize());
        }
    }
}
