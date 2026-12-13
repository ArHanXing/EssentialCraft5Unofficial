package com.flameforge.essentialcraft5.shim.core.transfer;

import com.flameforge.essentialcraft5.shim.items.IItemHandler;
import net.fabricmc.fabric.api.transfer.v1.item.ItemVariant;
import net.fabricmc.fabric.api.transfer.v1.storage.SlottedStorage;
import net.fabricmc.fabric.api.transfer.v1.storage.Storage;
import net.fabricmc.fabric.api.transfer.v1.storage.StorageView;
import net.fabricmc.fabric.api.transfer.v1.transaction.Transaction;
import net.minecraft.world.item.ItemStack;

import java.util.ArrayList;
import java.util.List;

final class ExternalItems implements IItemHandler {
    private final Storage<ItemVariant> storage;
    private final SlottedStorage<ItemVariant> slots;

    ExternalItems(Storage<ItemVariant> storage) {
        this.storage = storage;
        this.slots = storage instanceof SlottedStorage<ItemVariant> slotted ? slotted : null;
    }

    private List<StorageView<ItemVariant>> views() {
        List<StorageView<ItemVariant>> result = new ArrayList<>();
        storage.nonEmptyViews().forEach(result::add);
        return result;
    }

    private StorageView<ItemVariant> view(int slot) {
        if (slots != null) {
            return slots.getSlot(slot);
        }
        List<StorageView<ItemVariant>> entries = views();
        return slot < entries.size() ? entries.get(slot) : null;
    }

    @Override
    public int getSlots() {
        // 无固定格子的仓库另留一个放入新种类的入口。
        return slots == null ? views().size() + 1 : slots.getSlotCount();
    }

    @Override
    public ItemStack getStackInSlot(int slot) {
        StorageView<ItemVariant> view = view(slot);
        if (view == null || view.isResourceBlank()) {
            return ItemStack.EMPTY;
        }
        ItemVariant item = view.getResource();
        return item.toStack((int) Math.min(item.getItem().getMaxStackSize(), view.getAmount()));
    }

    @Override
    public ItemStack insertItem(int slot, ItemStack stack, boolean simulate) {
        if (stack.isEmpty()) {
            return ItemStack.EMPTY;
        }
        ItemVariant variant = ItemVariant.of(stack);
        Storage<ItemVariant> destination = slots == null ? storage : slots.getSlot(slot);
        if (slots == null) {
            StorageView<ItemVariant> existing = view(slot);
            if (existing != null && !existing.getResource().equals(variant)) {
                return stack;
            }
            if (existing == null && views().stream().anyMatch(v -> v.getResource().equals(variant))) {
                return stack;
            }
        }
        try (Transaction tx = Transaction.openNested(Transaction.getCurrentUnsafe())) {
            int accepted = Math.toIntExact(destination.insert(variant, stack.getCount(), tx));
            if (accepted < 0 || accepted > stack.getCount()) {
                throw new IllegalStateException("放入量超出请求范围");
            }
            if (!simulate) {
                tx.commit();
            }
            return accepted == stack.getCount() ? ItemStack.EMPTY : stack.copyWithCount(stack.getCount() - accepted);
        }
    }

    @Override
    public ItemStack extractItem(int slot, int amount, boolean simulate) {
        StorageView<ItemVariant> source = view(slot);
        if (source == null || source.isResourceBlank() || amount <= 0) {
            return ItemStack.EMPTY;
        }
        ItemVariant item = source.getResource();
        int count = Math.min(amount, item.getItem().getMaxStackSize());
        try (Transaction tx = Transaction.openNested(Transaction.getCurrentUnsafe())) {
            int taken = Math.toIntExact(source.extract(item, count, tx));
            if (taken < 0 || taken > count) {
                throw new IllegalStateException("取出量超出请求范围");
            }
            if (!simulate) {
                tx.commit();
            }
            return item.toStack(taken);
        }
    }

    @Override
    public int getSlotLimit(int slot) {
        StorageView<ItemVariant> view = view(slot);
        return view == null ? 64 : (int) Math.min(Integer.MAX_VALUE, view.getCapacity());
    }

    @Override
    public boolean isItemValid(int slot, ItemStack stack) {
        return !stack.isEmpty() && insertItem(slot, stack.copyWithCount(1), true).isEmpty();
    }
}
