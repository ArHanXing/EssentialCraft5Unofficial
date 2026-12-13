package com.flameforge.essentialcraft5.blockentity;

import net.minecraft.core.BlockPos;
import net.minecraft.core.HolderLookup;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.world.level.block.entity.BlockEntityType;
import net.minecraft.world.level.block.state.BlockState;

import java.util.function.IntSupplier;

// 原作配置 Balance 默认 -1，放下时在 [0, 2) 里随机：这是冰冻（≤0.5）和混沌（≥1.5）MRU 的唯一来源，所以这个随机不能修掉。
// 原作随机写在不存盘的 firstTick 里，每次区块加载都重新随机；这里第一次 tick 随机一次，连同已随机标记存盘。
// 拆掉重放会重新随机，要保留：玩家靠它刷平衡值。
public abstract class RandomBalanceBlockEntity extends MRUBlockEntity {

    public static final double RANDOM = -1D;

    private static final String TAG_ROLLED = "balance_rolled";

    private boolean balanceRolled;

    protected RandomBalanceBlockEntity(BlockEntityType<?> type, BlockPos pos, BlockState state, IntSupplier maxMRU, int slots) {
        super(type, pos, state, maxMRU, slots);
    }

    // 在 serverTick 开头调
    protected void applyBalance(double configured) {
        if (configured >= 0D) {
            mru.setBalance((float) configured);
            return;
        }
        if (!balanceRolled && level != null) {
            balanceRolled = true;
            mru.setBalance(level.random.nextFloat() * 2F);
            // 随机结果碰巧等于原值时 setBalance 不会标记存盘，这里补一下，免得「已随机」标记丢掉
            level.blockEntityChanged(worldPosition);
        }
    }

    public boolean isBalanceRolled() {
        return balanceRolled;
    }

    @Override
    protected void saveAdditional(CompoundTag tag, HolderLookup.Provider registries) {
        super.saveAdditional(tag, registries);
        tag.putBoolean(TAG_ROLLED, balanceRolled);
    }

    @Override
    public void loadAdditional(CompoundTag tag, HolderLookup.Provider registries) {
        super.loadAdditional(tag, registries);
        balanceRolled = tag.getBoolean(TAG_ROLLED);
    }
}
