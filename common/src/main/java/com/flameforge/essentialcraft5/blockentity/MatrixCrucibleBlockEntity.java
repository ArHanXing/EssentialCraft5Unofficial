package com.flameforge.essentialcraft5.blockentity;

import com.flameforge.essentialcraft5.config.ECConfig;
import com.flameforge.essentialcraft5.menu.MatrixCrucibleMenu;
import com.flameforge.essentialcraft5.registry.ECMatrix;
import net.minecraft.core.BlockPos;
import net.minecraft.core.HolderLookup;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.world.entity.player.Inventory;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.inventory.AbstractContainerMenu;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.block.state.BlockState;
import net.neoforged.neoforge.common.ModConfigSpec;
import org.jetbrains.annotations.Nullable;

import java.util.ArrayList;
import java.util.List;
import java.util.UUID;

// 祭品要亲手放，漏斗、管道一格都插不进；试炼开始后祭品格锁住，成功才消耗，失败原样留着。
// 锁只在内存里：试炼本来就不跨重启，下线算失败；挖掉台子时祭品照常掉，试炼也算失败。
public class MatrixCrucibleBlockEntity extends MRUBlockEntity {

    public static final int SLOT_GEM = 0;
    public static final int FIRST_OFFERING = 1;
    public static final int OFFERING_SLOTS = 4;
    public static final int SLOTS = FIRST_OFFERING + OFFERING_SLOTS;

    private static final String TAG_TRIAL = "trial_active";

    public static final class Config {
        public static ModConfigSpec.IntValue maxMRU;

        private Config() {
        }

        public static void define(ModConfigSpec.Builder builder) {
            builder.push("matrix_crucible");
            maxMRU = builder.comment("MRU capacity of the Matrix Crucible (trials from Rank 2 up take MRU from it). Keep it at least as large as the",
                            "biggest MRU cost in the rank data (100000 for Ranks 8 and 9 by default); a rank that needs more than this can never start.",
                            "矩阵淬炼台的 MRU 容量（二阶起的试炼从这里扣 MRU）。不要小于阶数据里最大的 MRU 要求（默认八、九阶各 10 万），",
                            "要的比容量还大的那一阶永远开始不了")
                    .defineInRange("max_mru", 100_000, 1, 100_000_000);
            builder.pop();
        }
    }

    @Nullable
    private UUID lockedBy;
    private boolean trialActiveClient;

    public MatrixCrucibleBlockEntity(BlockPos pos, BlockState state) {
        super(ECMatrix.MATRIX_CRUCIBLE_BE.get(), pos, state, () -> ECConfig.get(Config.maxMRU), SLOTS);
    }

    public static boolean slotRule(int slot, ItemStack stack) {
        return defaultSlotRule(slot, stack);
    }

    public static boolean isOfferingSlot(int slot) {
        return slot >= FIRST_OFFERING && slot < SLOTS;
    }

    @Override
    public boolean isItemValid(int slot, ItemStack stack) {
        return slotRule(slot, stack);
    }

    @Override
    protected boolean canAutomationInsert(int slot, ItemStack stack) {
        return false;
    }

    @Override
    protected boolean syncInventoryToClient() {
        return false;
    }

    @Override
    protected boolean syncBalanceToClient() {
        return false;
    }

    // 直接引用槽里的那一堆，别改
    public List<ItemStack> offerings() {
        List<ItemStack> out = new ArrayList<>(OFFERING_SLOTS);
        for (int i = 0; i < OFFERING_SLOTS; i++) {
            out.add(inventory.getStackInSlot(FIRST_OFFERING + i));
        }
        return out;
    }

    public void consumeOffering(int index, int count) {
        if (index < 0 || index >= OFFERING_SLOTS || count <= 0) {
            return;
        }
        inventory.extractItem(FIRST_OFFERING + index, count, false);
    }

    @Nullable
    public UUID lockedBy() {
        return lockedBy;
    }

    public boolean isLocked() {
        return lockedBy != null;
    }

    public void setLockedBy(@Nullable UUID player) {
        if (level == null || level.isClientSide) {
            return;
        }
        boolean changed = (lockedBy == null) != (player == null);
        lockedBy = player;
        if (changed) {
            markClientDirty();
        }
    }

    public boolean isTrialActiveClient() {
        return trialActiveClient;
    }

    @Override
    public CompoundTag getUpdateTag(HolderLookup.Provider registries) {
        CompoundTag tag = super.getUpdateTag(registries);
        if (lockedBy != null) {
            tag.putBoolean(TAG_TRIAL, true);
        }
        return tag;
    }

    @Override
    public void loadAdditional(CompoundTag tag, HolderLookup.Provider registries) {
        super.loadAdditional(tag, registries);
        // 只随更新包来，存档里没有；服务端读档时读成 false，不碰内存里的锁
        trialActiveClient = tag.getBoolean(TAG_TRIAL);
    }

    @Override
    public @Nullable AbstractContainerMenu createMenu(int id, Inventory inventory, Player player) {
        return new MatrixCrucibleMenu(id, inventory, this);
    }
}
