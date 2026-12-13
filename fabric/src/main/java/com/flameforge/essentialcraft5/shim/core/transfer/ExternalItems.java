package com.flameforge.essentialcraft5.shim.core.transfer;

import com.flameforge.essentialcraft5.shim.items.IItemHandler;
import net.fabricmc.fabric.api.transfer.v1.item.ItemVariant;
import net.fabricmc.fabric.api.transfer.v1.storage.SlottedStorage;
import net.fabricmc.fabric.api.transfer.v1.storage.Storage;
import net.fabricmc.fabric.api.transfer.v1.storage.StorageView;
import net.fabricmc.fabric.api.transfer.v1.transaction.Transaction;
import net.minecraft.world.item.ItemStack;
import org.jetbrains.annotations.Nullable;

import java.util.ArrayList;
import java.util.List;
import java.util.function.BooleanSupplier;

final class ExternalItems implements IItemHandler {
    private final Storage<ItemVariant> storage;
    private final SlottedStorage<ItemVariant> slots;
    private final BooleanSupplier available;
    private final @Nullable StackSlot container;

    ExternalItems(Storage<ItemVariant> storage, BooleanSupplier available, @Nullable StackSlot container) {
        this.storage = storage;
        this.available = available;
        this.container = container;
        this.slots = storage instanceof SlottedStorage<ItemVariant> slotted ? slotted : null;
    }

    private List<StorageView<ItemVariant>> views() {
        List<StorageView<ItemVariant>> result = new ArrayList<>();
        storage.nonEmptyViews().forEach(result::add);
        return result;
    }

    private StorageView<ItemVariant> view(int slot) {
        if (!available.getAsBoolean() || slot < 0) {
            return null;
        }
        if (slots != null) {
            return slot < slots.getSlotCount() ? slots.getSlot(slot) : null;
        }
        List<StorageView<ItemVariant>> entries = views();
        return slot < entries.size() ? entries.get(slot) : null;
    }

    @Override
    public int getSlots() {
        if (!available.getAsBoolean()) {
            return 0;
        }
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
        return item.toStack((int) Math.min(item.toStack().getMaxStackSize(), view.getAmount()));
    }

    @Override
    public ItemStack insertItem(int slot, ItemStack stack, boolean simulate) {
        if (stack.isEmpty() || slot < 0 || slot >= getSlots()) {
            return stack;
        }
        ItemVariant variant = ItemVariant.of(stack);
        Storage<ItemVariant> destination = slots == null ? storage : slots.getSlot(slot);
        if (slots == null) {
            // 无槽仓库可能分多次报告同一种物品。模拟时不能对同一份剩余空间重复计数。
            List<StorageView<ItemVariant>> current = views();
            int first = 0;
            while (first < current.size() && !current.get(first).getResource().equals(variant)) {
                first++;
            }
            if (slot != first) {
                return stack;
            }
        }
        try (Transaction tx = Transaction.openNested(Transaction.getCurrentUnsafe())) {
            int accepted = Math.toIntExact(destination.insert(variant, stack.getCount(), tx));
            if (accepted < 0 || accepted > stack.getCount()) {
                throw new IllegalStateException("放入量超出请求范围");
            }
            if (accepted == 0 || container != null && !container.finish(tx, simulate)) {
                return stack;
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
        int count = Math.min(amount, item.toStack().getMaxStackSize());
        try (Transaction tx = Transaction.openNested(Transaction.getCurrentUnsafe())) {
            int taken = Math.toIntExact(source.extract(item, count, tx));
            if (taken < 0 || taken > count) {
                throw new IllegalStateException("取出量超出请求范围");
            }
            if (taken == 0 || container != null && !container.finish(tx, simulate)) {
                return ItemStack.EMPTY;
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
