package com.flameforge.essentialcraft5.blockentity;

import com.flameforge.essentialcraft5.enrichment.EnrichmentStorage;
import com.flameforge.essentialcraft5.registry.ECEnrichment;
import net.minecraft.core.BlockPos;
import net.minecraft.core.HolderLookup;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.chat.Component;
import net.minecraft.util.Mth;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.state.BlockState;

// 设定用整数比较，没有浮点误差；输出存盘，重进世界后不会先断一下。
// 不再要求仓里有 MRU 聚集体（原作研究书没写）；提示由服务端发，原作在客户端拼，设定可能对不上
public class EnrichmentRedstoneControllerBlockEntity extends EnrichmentPartBlockEntity {

    public static final int MAX_SETTING = 10;
    /** 原作每 20 tick 更新一次 */
    public static final int UPDATE_INTERVAL = 20;

    private static final String TAG_SETTING = "setting";
    private static final String TAG_POWERED = "powered";

    private int setting;
    private boolean powered;
    private int timer;

    public EnrichmentRedstoneControllerBlockEntity(BlockPos pos, BlockState state) {
        super(ECEnrichment.EC_REDSTONE_CONTROLLER_BE.get(), pos, state);
    }

    public static void serverTick(Level level, BlockPos pos, BlockState state, EnrichmentRedstoneControllerBlockEntity be) {
        if (++be.timer >= UPDATE_INTERVAL) {
            be.timer = 0;
            be.update();
        }
    }

    public int getSetting() {
        return setting;
    }

    public boolean isPowered() {
        return powered;
    }

    public void cycleSetting() {
        setting = (setting + 1) % (MAX_SETTING + 1);
        timer = UPDATE_INTERVAL;
        if (level != null) {
            level.blockEntityChanged(worldPosition);
        }
    }

    public void setSetting(int value) {
        setting = Mth.clamp(value, 0, MAX_SETTING);
        timer = UPDATE_INTERVAL;
        if (level != null) {
            level.blockEntityChanged(worldPosition);
        }
    }

    public boolean computeOutput() {
        EnrichmentControllerBlockEntity controller = link.controller();
        if (controller == null) {
            return false;
        }
        EnrichmentStorage storage = controller.storage();
        long max = storage.getMaxMRU();
        return max > 0 && storage.getMRU() * (long) MAX_SETTING >= setting * max;
    }

    public void update() {
        if (level == null || level.isClientSide) {
            return;
        }
        boolean now = computeOutput();
        if (now != powered) {
            powered = now;
            level.blockEntityChanged(worldPosition);
            level.updateNeighborsAt(worldPosition, getBlockState().getBlock());
        }
    }

    public Component settingMessage() {
        if (setting == 0) {
            return Component.translatable("message.essentialcraft5.ec_redstone_controller.always");
        }
        if (setting >= MAX_SETTING) {
            return Component.translatable("message.essentialcraft5.ec_redstone_controller.full");
        }
        return Component.translatable("message.essentialcraft5.ec_redstone_controller.above", setting * 10);
    }

    @Override
    protected void saveAdditional(CompoundTag tag, HolderLookup.Provider registries) {
        super.saveAdditional(tag, registries);
        tag.putInt(TAG_SETTING, setting);
        tag.putBoolean(TAG_POWERED, powered);
    }

    @Override
    public void loadAdditional(CompoundTag tag, HolderLookup.Provider registries) {
        super.loadAdditional(tag, registries);
        setting = Mth.clamp(tag.getInt(TAG_SETTING), 0, MAX_SETTING);
        powered = tag.getBoolean(TAG_POWERED);
    }
}
