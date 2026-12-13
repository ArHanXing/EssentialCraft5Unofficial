package com.flameforge.essentialcraft5.blockentity;

import com.flameforge.essentialcraft5.config.ECConfig;
import com.flameforge.essentialcraft5.data.StackData;
import com.flameforge.essentialcraft5.item.BoundGemItem;
import com.flameforge.essentialcraft5.menu.IntersectorMenu;
import com.flameforge.essentialcraft5.mru.MRULink;
import com.flameforge.essentialcraft5.registry.ECEnrichment;
import net.minecraft.core.BlockPos;
import net.minecraft.core.GlobalPos;
import net.minecraft.world.entity.player.Inventory;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.inventory.AbstractContainerMenu;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.block.state.BlockState;
import net.neoforged.neoforge.common.ModConfigSpec;
import org.jetbrains.annotations.Nullable;

// 1 号槽在 serverTick 里用 MRULink.pull 自己拉，规则同 0 号槽；原作 mruStorage.update 两个槽各调一次
public class IntersectorBlockEntity extends MRUBlockEntity {

    public static final class Config {
        public static ModConfigSpec.IntValue maxMRU;

        public static void define(ModConfigSpec.Builder builder) {
            builder.push("intersector");
            maxMRU = builder.defineInRange("max_mru", ECConfig.DEVICE_MAX_MRU, 1, Integer.MAX_VALUE);
            builder.pop();
        }
    }

    public static final int SLOT_GEM = 0;
    public static final int SLOT_GEM_2 = 1;
    private static final int FULL_REFRESH = 20;

    private MRULink.Status secondStatus = MRULink.Status.NO_GEM;
    private int secondRefresh;
    private ItemStack cachedGem = ItemStack.EMPTY;
    @Nullable
    private Object cachedGemTag;
    @Nullable
    private GlobalPos cachedTarget;

    public IntersectorBlockEntity(BlockPos pos, BlockState state) {
        super(ECEnrichment.INTERSECTOR_BE.get(), pos, state, () -> ECConfig.get(Config.maxMRU), 2);
    }

    public static boolean slotRule(int slot, ItemStack stack) {
        return stack.getItem() instanceof BoundGemItem;
    }

    @Override
    public boolean isItemValid(int slot, ItemStack stack) {
        return slotRule(slot, stack);
    }

    public MRULink.Status getSecondLinkStatus() {
        return secondStatus;
    }

    @Override
    protected void serverTick() {
        ItemStack gem = inventory.getStackInSlot(SLOT_GEM_2);
        if (!(gem.getItem() instanceof BoundGemItem)) {
            secondStatus = MRULink.Status.NO_GEM;
            return;
        }
        if (mru.getMRU() >= mru.getMaxMRU() && secondRefresh-- > 0) {
            return;
        }
        secondRefresh = FULL_REFRESH;
        if (gem != cachedGem || StackData.identity(gem) != cachedGemTag) {
            cachedGem = gem;
            cachedGemTag = StackData.identity(gem);
            cachedTarget = BoundGemItem.getTarget(gem);
        }
        secondStatus = MRULink.pull(level, worldPosition, mru, cachedTarget, linkRange(), linkCrossDimension());
    }

    @Override
    public @Nullable AbstractContainerMenu createMenu(int id, Inventory inventory, Player player) {
        return new IntersectorMenu(id, inventory, this);
    }
}
