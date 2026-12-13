package com.flameforge.essentialcraft5.mru;

import com.flameforge.essentialcraft5.api.IMRUHandlerItem;
import com.flameforge.essentialcraft5.data.ItemMRU;
import net.minecraft.util.Mth;
import net.minecraft.world.item.ItemStack;
import org.jetbrains.annotations.Nullable;

import java.util.function.ToIntFunction;

// 旧档的 mru / balance / storage 在 custom_data 顶层，第一次写时挪进组件。
// 视图每次查询现建，读写都直接读组件，不缓存。
public class MRUItemStorage implements IMRUHandlerItem {

    private final ItemStack stack;
    private final ToIntFunction<ItemStack> maxMRU;
    @Nullable
    private final Boolean fixedStorage;

    public MRUItemStorage(ItemStack stack, int maxMRU) {
        this(stack, maxMRU, null);
    }

    public MRUItemStorage(ItemStack stack, int maxMRU, @Nullable Boolean fixedStorage) {
        this(stack, s -> maxMRU, fixedStorage);
    }

    // 视图可能被调用方拿着跨过几次改动，容量不能在构造时定死，每次读写按当时的数据算
    public MRUItemStorage(ItemStack stack, ToIntFunction<ItemStack> maxMRU, @Nullable Boolean fixedStorage) {
        this.stack = stack;
        this.maxMRU = maxMRU;
        this.fixedStorage = fixedStorage;
    }

    @Override
    public int getMaxMRU() {
        return Math.max(0, maxMRU.applyAsInt(stack));
    }

    @Override
    public int getMRU() {
        return Mth.clamp(ItemMRU.get(stack).mru(), 0, getMaxMRU());
    }

    @Override
    public void setMRU(int amount) {
        ItemMRU.set(stack, ItemMRU.get(stack).withMRU(Mth.clamp(amount, 0, getMaxMRU())));
    }

    @Override
    public int addMRU(int amount, boolean doAdd) {
        if (amount <= 0) {
            return amount;
        }
        int max = getMaxMRU();
        long total = (long) getMRU() + amount;
        if (total >= max) {
            if (doAdd) {
                setMRU(max);
            }
            return (int) (total - max);
        }
        if (doAdd) {
            setMRU((int) total);
        }
        return 0;
    }

    @Override
    public int extractMRU(int amount, boolean doExtract) {
        if (amount <= 0) {
            return 0;
        }
        int current = getMRU();
        if (current <= amount) {
            if (doExtract && current > 0) {
                setMRU(0);
            }
            return current;
        }
        if (doExtract) {
            setMRU(current - amount);
        }
        return amount;
    }

    @Override
    public float getBalance() {
        return MRUBalance.clamp(ItemMRU.get(stack).balance());
    }

    @Override
    public void setBalance(float balance) {
        ItemMRU.set(stack, ItemMRU.get(stack).withBalance(MRUBalance.clamp(balance)));
    }

    @Override
    public boolean isStorage() {
        if (fixedStorage != null) {
            return fixedStorage;
        }
        return ItemMRU.get(stack).storage();
    }

    @Override
    public void setStorage(boolean storage) {
        if (fixedStorage == null) {
            ItemMRU.set(stack, ItemMRU.get(stack).withStorage(storage));
        }
    }
}
