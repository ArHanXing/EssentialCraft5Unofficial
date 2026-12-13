package com.flameforge.essentialcraft5.shim.core.transfer;

import net.fabricmc.fabric.api.transfer.v1.transaction.Transaction;

public final class TransferScopeTest {
    private int value;
    private int notifications;

    private void change(Transaction tx, int amount) {
        TransferScope.run(tx, () -> {
            value += amount;
            TransferScope.record(() -> value -= amount, () -> notifications++);
            return amount;
        });
    }

    public static void main(String[] args) {
        TransferScopeTest test = new TransferScopeTest();
        try (Transaction outer = Transaction.openOuter()) {
            test.change(outer, 10);
            try (Transaction child = outer.openNested()) {
                test.change(child, 3);
            }
            test.check(10, 0);
            try (Transaction child = outer.openNested()) {
                test.change(child, 2);
                child.commit();
            }
            test.check(12, 0);
        }
        test.check(0, 0);
        try (Transaction outer = Transaction.openOuter()) {
            test.change(outer, 4);
            try (Transaction child = outer.openNested()) {
                test.change(child, 2);
                child.commit();
            }
            outer.commit();
        }
        test.check(6, 2);
        try (Transaction outer = Transaction.openOuter()) {
            test.change(outer, 5);
        }
        test.check(6, 2);
        verifySlots();
    }

    private static void verifySlots() {
        Object first = new Object();
        Object second = new Object();
        int[] counts = new int[4];
        try (Transaction parent = Transaction.openOuter()) {
            deliver(parent, first, 0, 1, counts);
            try (Transaction child = parent.openNested()) {
                deliver(child, first, 0, 20, counts);
                deliver(child, second, 0, 30, counts);
            }
            try (Transaction child = parent.openNested()) {
                deliver(child, first, 0, 2, counts);
                deliver(child, first, 1, 4, counts);
                deliver(child, second, 0, 8, counts);
                child.commit();
            }
            if (counts[0] != 0 || counts[1] != 0 || counts[2] != 0 || counts[3] != 0) {
                throw new AssertionError("最外层提交前已执行回调");
            }
            parent.commit();
        }
        if (counts[0] != 3 || counts[1] != 3 || counts[2] != 15 || counts[3] != 89) {
            throw new AssertionError("分槽合并或嵌套回滚出错：" + java.util.Arrays.toString(counts));
        }
    }

    private static void deliver(Transaction tx, Object owner, int slot, int amount, int[] counts) {
        TransferScope.run(tx, () -> {
            TransferScope.afterSlotChange(owner, slot, () -> counts[0]++);
            TransferScope.afterInsert(owner, slot, amount, total -> {
                counts[1]++;
                counts[2] += total;
                counts[3] += total * total;
            });
            return amount;
        });
    }

    private void check(int expected, int sent) {
        if (value != expected || notifications != sent || TransferScope.current() != null) {
            throw new AssertionError("value=" + value + ", notifications=" + notifications);
        }
    }
}
