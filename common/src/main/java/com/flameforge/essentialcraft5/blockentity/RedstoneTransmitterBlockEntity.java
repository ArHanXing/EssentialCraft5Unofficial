package com.flameforge.essentialcraft5.blockentity;

import com.flameforge.essentialcraft5.block.RedstoneTransmitterBlock;
import com.flameforge.essentialcraft5.config.ECConfig;
import com.flameforge.essentialcraft5.data.StackData;
import com.flameforge.essentialcraft5.item.BoundGemItem;
import com.flameforge.essentialcraft5.menu.RedstoneTransmitterMenu;
import com.flameforge.essentialcraft5.registry.ECRedstoneTools;
import com.flameforge.essentialcraft5.util.ECLevels;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.GlobalPos;
import net.minecraft.util.Mth;
import net.minecraft.world.entity.player.Inventory;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.inventory.AbstractContainerMenu;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.state.BlockState;
import net.neoforged.neoforge.common.ModConfigSpec;
import org.jetbrains.annotations.Nullable;

// 宝石绑的是别的维度给 0：原作研究书说不能跨维度，代码却不核对，读的是本维度同坐标。
// 目标周围 ±2 格的区块没加载完给 0，绝不触发加载：读信号会问邻居、实心邻居还会问邻居的邻居；±2 最多跨 2×2 个区块，查四个角就够。
// 目标六个邻居里有红石传递器给 0，原作防串联。宝石是谁绑的由绑定宝石自己管，这里只读信号、不改别人的东西，不需要主人。
// 物品栏不发给客户端：渲染用不到，宝石里又记着远处的坐标。
public class RedstoneTransmitterBlockEntity extends MRUBlockEntity {

    public static final class Config {
        public static ModConfigSpec.IntValue updateInterval;

        public static void define(ModConfigSpec.Builder builder) {
            builder.push("redstone_transmitter");
            updateInterval = builder.comment("How often (in ticks) a redstone transmitter re-reads the signal at the transmitter its bound gem points to.",
                            "红石传递器每隔多少刻重读一次绑定宝石指向的那个传递器收到的信号")
                    .defineInRange("update_interval_ticks", 2, 1, 20);
            builder.pop();
        }
    }

    public static final int SLOT_GEM = 0;
    public static final int SLOTS = 1;

    // 序号随菜单同步，只能在末尾追加
    public enum Link {
        NO_GEM,
        UNBOUND,
        OTHER_DIMENSION,
        SELF,
        NOT_LOADED,
        NOT_TRANSMITTER,
        CHAINED,
        LINKED;

        private static final Link[] VALUES = values();

        public static Link byId(int id) {
            return id >= 0 && id < VALUES.length ? VALUES[id] : NO_GEM;
        }
    }

    private long lastUpdate = -1L;
    private Link link = Link.NO_GEM;

    private ItemStack cachedGem = ItemStack.EMPTY;
    @Nullable
    private Object cachedGemTag;
    @Nullable
    private GlobalPos cachedTarget;

    public RedstoneTransmitterBlockEntity(BlockPos pos, BlockState state) {
        super(ECRedstoneTools.REDSTONE_TRANSMITTER_BE.get(), pos, state, () -> 0, SLOTS);
    }

    public static boolean slotRule(int slot, ItemStack stack) {
        return slot == SLOT_GEM && stack.getItem() instanceof BoundGemItem;
    }

    @Override
    public boolean isItemValid(int slot, ItemStack stack) {
        return slotRule(slot, stack);
    }

    @Override
    protected boolean hasBoundGemSlot() {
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

    public Link link() {
        return link;
    }

    public int power() {
        BlockState state = getBlockState();
        return state.hasProperty(RedstoneTransmitterBlock.POWER) ? state.getValue(RedstoneTransmitterBlock.POWER) : 0;
    }

    @Override
    protected void serverTick() {
        if (level == null) {
            return;
        }
        long now = level.getGameTime();
        // 按游戏时间：方块实体 tick 被别的模组节流（隔几刻才调一次）时也不会一直错过
        if (lastUpdate >= 0L && now >= lastUpdate && now - lastUpdate < ECConfig.get(Config.updateInterval)) {
            return;
        }
        lastUpdate = now;
        refresh();
    }

    public void refresh() {
        if (level == null || level.isClientSide) {
            return;
        }
        int value = computePower();
        BlockState state = getBlockState();
        if (state.hasProperty(RedstoneTransmitterBlock.POWER) && state.getValue(RedstoneTransmitterBlock.POWER) != value) {
            level.setBlock(worldPosition, state.setValue(RedstoneTransmitterBlock.POWER, value), Block.UPDATE_ALL);
        }
    }

    private int computePower() {
        ItemStack gem = inventory.getStackInSlot(SLOT_GEM);
        if (!(gem.getItem() instanceof BoundGemItem)) {
            link = Link.NO_GEM;
            return 0;
        }
        GlobalPos target = target(gem);
        if (target == null) {
            link = Link.UNBOUND;
            return 0;
        }
        if (!target.dimension().equals(level.dimension())) {
            link = Link.OTHER_DIMENSION;
            return 0;
        }
        BlockPos at = target.pos();
        if (at.equals(worldPosition)) {
            link = Link.SELF;
            return 0;
        }
        if (level.isOutsideBuildHeight(at)) {
            link = Link.NOT_TRANSMITTER;
            return 0;
        }
        if (!areaLoaded(level, at)) {
            link = Link.NOT_LOADED;
            return 0;
        }
        if (!(level.getBlockState(at).getBlock() instanceof RedstoneTransmitterBlock)) {
            link = Link.NOT_TRANSMITTER;
            return 0;
        }
        for (Direction direction : Direction.values()) {
            if (level.getBlockState(at.relative(direction)).getBlock() instanceof RedstoneTransmitterBlock) {
                link = Link.CHAINED;
                return 0;
            }
        }
        link = Link.LINKED;
        return Mth.clamp(level.getBestNeighborSignal(at), 0, 15);
    }

    @Nullable
    private GlobalPos target(ItemStack gem) {
        if (gem != cachedGem || StackData.identity(gem) != cachedGemTag) {
            cachedGem = gem;
            cachedGemTag = StackData.identity(gem);
            cachedTarget = BoundGemItem.getTarget(gem);
        }
        return cachedTarget;
    }

    public static boolean areaLoaded(Level level, BlockPos at) {
        return ECLevels.isFullyLoaded(level, at.offset(-2, 0, -2))
                && ECLevels.isFullyLoaded(level, at.offset(2, 0, -2))
                && ECLevels.isFullyLoaded(level, at.offset(-2, 0, 2))
                && ECLevels.isFullyLoaded(level, at.offset(2, 0, 2));
    }

    @Override
    public @Nullable AbstractContainerMenu createMenu(int id, Inventory inventory, Player player) {
        return new RedstoneTransmitterMenu(id, inventory, this);
    }
}
