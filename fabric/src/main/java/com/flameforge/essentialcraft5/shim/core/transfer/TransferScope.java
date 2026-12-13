package com.flameforge.essentialcraft5.shim.core.transfer;

import net.fabricmc.fabric.api.transfer.v1.transaction.TransactionContext;
import net.fabricmc.fabric.api.transfer.v1.transaction.base.SnapshotParticipant;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.function.IntConsumer;
import java.util.function.LongSupplier;

public final class TransferScope extends SnapshotParticipant<Integer> {
    private static final ThreadLocal<TransferScope> LOCAL = ThreadLocal.withInitial(TransferScope::new);
    private static final ThreadLocal<TransactionContext> ACTIVE = new ThreadLocal<>();
    private final List<Change> changes = new ArrayList<>();

    private record Slot(Object owner, int index, boolean automatic) {
    }

    private record Change(Runnable undo, IntConsumer commit, Slot slot, int count) {
    }

    private TransferScope() {
    }

    public static long run(TransactionContext transaction, LongSupplier operation) {
        TransactionContext parent = ACTIVE.get();
        ACTIVE.set(transaction);
        try {
            return operation.getAsLong();
        } finally {
            if (parent == null) {
                ACTIVE.remove();
            } else {
                ACTIVE.set(parent);
            }
        }
    }

    public static TransactionContext current() {
        return ACTIVE.get();
    }

    public static void record(Runnable undo, Runnable commit) {
        defer(undo, ignored -> commit.run(), null, 0);
    }

    public static void afterInsert(Object owner, int slot, int count, IntConsumer commit) {
        defer(null, commit, new Slot(owner, slot, true), count);
    }

    public static void afterSlotChange(Object owner, int slot, Runnable commit) {
        defer(null, ignored -> commit.run(), new Slot(owner, slot, false), 0);
    }

    private static void defer(Runnable undo, IntConsumer commit, Slot slot, int count) {
        TransactionContext tx = current();
        if (tx == null) {
            commit.accept(count);
        } else {
            TransferScope scope = LOCAL.get();
            scope.updateSnapshots(tx);
            scope.changes.add(new Change(undo, commit, slot, count));
        }
    }

    public static void afterCommit(Runnable action) {
        record(null, action);
    }

    @Override
    protected Integer createSnapshot() {
        return changes.size();
    }

    @Override
    protected void readSnapshot(Integer size) {
        // 内层撤销只回到自己开始时的位置，外层的待通知项不能一起清掉。
        while (changes.size() > size) {
            Change change = changes.remove(changes.size() - 1);
            if (change.undo != null) {
                change.undo.run();
            }
        }
    }

    @Override
    protected void onFinalCommit() {
        List<Change> committed = List.copyOf(changes);
        changes.clear();
        // 合成器按“当前数量减去送入量”区分手放。同槽分次送入时只看一次最后的数量。
        Map<Slot, Integer> totals = new HashMap<>();
        for (Change change : committed) {
            if (change.slot != null) {
                totals.merge(change.slot, change.count, Math::addExact);
            }
        }
        for (Change change : committed) {
            if (change.slot == null) {
                change.commit.accept(change.count);
            } else {
                Integer count = totals.remove(change.slot);
                if (count != null) {
                    change.commit.accept(count);
                }
            }
        }
    }
}
