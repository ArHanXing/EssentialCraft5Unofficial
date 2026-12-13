package com.flameforge.essentialcraft5.enrichment;

import com.flameforge.essentialcraft5.mru.MRUBalance;
import com.flameforge.essentialcraft5.mru.MRUStorage;
import net.minecraft.nbt.CompoundTag;

import java.util.function.IntSupplier;

// 继承 MRUStorage 只为能直接交给 MRULink.pull、MachineData，存量和平衡值都用自己的字段。
// 存量可以高于上限：拆掉存储方块时上限变小，原作下次加 MRU 就截断白白删掉；这里超出的原样保留、只出不进，读档也不截（那时结构还没扫）
public class EnrichmentStorage extends MRUStorage {

    private static final String TAG_MRU = "mru";
    private static final String TAG_BALANCE = "balance";

    private int stored;
    private float balance = MRUBalance.PURE;
    private Runnable changed = () -> {};

    public EnrichmentStorage(IntSupplier capacity) {
        super(capacity);
    }

    @Override
    public EnrichmentStorage onChanged(Runnable onChanged) {
        this.changed = onChanged;
        return this;
    }

    @Override
    public int getMRU() {
        return stored;
    }

    // 存量本来就超出时往下调不会被截到上限
    @Override
    public void setMRU(int amount) {
        int value = Math.max(0, Math.min(amount, Math.max(getMaxMRU(), stored)));
        if (value != stored) {
            stored = value;
            changed.run();
        }
    }

    @Override
    public int addMRU(int amount, boolean doAdd) {
        if (amount <= 0) {
            return amount;
        }
        int max = getMaxMRU();
        if (stored >= max) {
            // 满了，或者超出上限（只出不进）
            return amount;
        }
        long total = (long) stored + amount;
        if (total >= max) {
            if (doAdd) {
                set(max);
            }
            return (int) (total - max);
        }
        if (doAdd) {
            set((int) total);
        }
        return 0;
    }

    @Override
    public int extractMRU(int amount, boolean doExtract) {
        if (amount <= 0) {
            return 0;
        }
        int taken = Math.min(amount, stored);
        if (doExtract && taken > 0) {
            set(stored - taken);
        }
        return taken;
    }

    @Override
    public float getBalance() {
        return balance;
    }

    @Override
    public void setBalance(float balance) {
        float value = MRUBalance.clamp(balance);
        if (value != this.balance) {
            this.balance = value;
            changed.run();
        }
    }

    public boolean isOverCapacity() {
        return stored > getMaxMRU();
    }

    private void set(int value) {
        if (value != stored) {
            stored = value;
            changed.run();
        }
    }

    @Override
    public CompoundTag serializeNBT() {
        CompoundTag tag = new CompoundTag();
        tag.putInt(TAG_MRU, stored);
        tag.putFloat(TAG_BALANCE, balance);
        return tag;
    }

    @Override
    public void deserializeNBT(CompoundTag tag) {
        stored = Math.max(0, tag.getInt(TAG_MRU));
        balance = tag.contains(TAG_BALANCE) ? MRUBalance.clamp(tag.getFloat(TAG_BALANCE)) : MRUBalance.PURE;
    }
}
