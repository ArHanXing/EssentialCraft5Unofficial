package com.flameforge.essentialcraft5.blockentity;

import com.flameforge.essentialcraft5.config.ECConfig;
import com.flameforge.essentialcraft5.item.BoundGemItem;
import com.flameforge.essentialcraft5.menu.DimensionalTransceiverMenu;
import com.flameforge.essentialcraft5.mru.MRULink;
import com.flameforge.essentialcraft5.registry.ECVoidMachines;
import net.minecraft.core.BlockPos;
import net.minecraft.world.entity.player.Inventory;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.inventory.AbstractContainerMenu;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraftforge.common.ForgeConfigSpec;
import org.jetbrains.annotations.Nullable;

// 跨维度用 server.getLevel（不初始化维度），只读已完全加载的区块，绝不同步加载；源头区块已加载但不 tick 时，抽走的 MRU 照样立即标记存盘。
// 只放创造栏，原作没有配方、战利品、交易。以后要给配方时必须再加「源头主人 = 收发器主人」和同维度距离上限
public class DimensionalTransceiverBlockEntity extends MRUBlockEntity {

    public static final class Config {
        public static ForgeConfigSpec.IntValue maxMRU;
        public static ForgeConfigSpec.BooleanValue allowDimensionalTransfer;

        public static void define(ForgeConfigSpec.Builder builder) {
            builder.push("dimensional_transceiver");
            maxMRU = builder.comment("MRU capacity.", "MRU 容量")
                    .defineInRange("max_mru", ECConfig.DEVICE_MAX_MRU, 1, Integer.MAX_VALUE);
            allowDimensionalTransfer = builder.comment("Allow the bound gem to point at an MRU source in another dimension (same dimension: unlimited range either way).",
                            "允许绑定宝石连到别的维度的 MRU 源（同一维度不管开不开都不限距离）")
                    .define("allow_dimensional_transfer", true);
            builder.pop();
        }
    }

    public static final int SLOTS = 1;

    @Nullable
    private Boolean testAllowDimensional;

    public DimensionalTransceiverBlockEntity(BlockPos pos, BlockState state) {
        super(ECVoidMachines.DIMENSIONAL_TRANSCEIVER_BE.get(), pos, state, () -> ECConfig.get(Config.maxMRU), SLOTS);
    }

    // 原作 MRUTileRangelessStorage / MRUTileCrossDimStorage 都不查距离
    @Override
    protected int linkRange() {
        return MRULink.UNLIMITED;
    }

    @Override
    protected boolean linkCrossDimension() {
        return testAllowDimensional != null ? testAllowDimensional : ECConfig.get(Config.allowDimensionalTransfer);
    }

    /** 从别的维度拉 MRU 要动那边的机器，那边可能正在自己的线程上 tick */
    @Override
    protected boolean deferTick() {
        return linkCrossDimension() && linksOtherDimension();
    }

    // 不碰配置文件：服务端配置自动存盘，文件监视器会冲掉测试里设的值
    public void setTestAllowDimensional(@Nullable Boolean allow) {
        testAllowDimensional = allow;
    }

    public static boolean slotRule(int slot, ItemStack stack) {
        return stack.getItem() instanceof BoundGemItem;
    }

    @Override
    public boolean isItemValid(int slot, ItemStack stack) {
        return slotRule(slot, stack);
    }

    // 宝石里记着源头的坐标，可能在别的维度，不发给附近的人；渲染也用不到
    @Override
    protected boolean syncInventoryToClient() {
        return false;
    }

    @Override
    protected boolean syncBalanceToClient() {
        return false;
    }

    @Override
    public @Nullable AbstractContainerMenu createMenu(int id, Inventory inventory, Player player) {
        return new DimensionalTransceiverMenu(id, inventory, this);
    }
}
