package com.flameforge.essentialcraft5.shim.core.transfer;

import net.fabricmc.fabric.api.transfer.v1.item.ItemVariant;
import net.fabricmc.fabric.api.transfer.v1.item.base.SingleItemStorage;
import net.fabricmc.fabric.api.transfer.v1.transaction.TransactionContext;
import net.minecraft.world.item.ItemStack;

import java.util.Set;

final class StackSlot extends SingleItemStorage {
    private final ItemStack stack;
    private ItemVariant expected;

    StackSlot(ItemStack stack) {
        this.stack = stack;
        expected = variant = ItemVariant.of(stack);
        amount = 1;
    }

    @Override
    protected long getCapacity(ItemVariant resource) {
        return resource.getItem() == stack.getItem() ? 1 : 0;
    }

    boolean available() {
        return stack.getCount() == 1 && expected.matches(stack);
    }

    boolean finish(TransactionContext tx, boolean simulate) {
        if (!available() || amount != 1 || variant.getItem() != stack.getItem()) {
            return false;
        }
        if (!simulate && !expected.equals(variant)) {
            ItemVariant previous = expected;
            // 先写回，再让外层事务决定是否撤销。同一潜影盒被再次查询时不能读出旧物品。
            TransferScope.run(tx, () -> {
                TransferScope.record(() -> write(previous), () -> {});
                write(variant);
                return 0;
            });
        }
        return true;
    }

    private void write(ItemVariant replacement) {
        var components = replacement.toStack().getComponents();
        for (var key : Set.copyOf(stack.getComponents().keySet())) {
            if (!components.has(key)) {
                stack.remove(key);
            }
        }
        stack.applyComponents(components);
        expected = replacement;
    }
}
