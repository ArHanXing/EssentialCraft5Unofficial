package com.flameforge.essentialcraft5.blockentity;

import com.flameforge.essentialcraft5.ambience.MachineAmbience;
import com.flameforge.essentialcraft5.ambience.MachineAmbiences;
import com.flameforge.essentialcraft5.config.ECConfig;
import com.flameforge.essentialcraft5.menu.SunRayAbsorberMenu;
import com.flameforge.essentialcraft5.registry.ECSolar;
import net.minecraft.core.BlockPos;
import net.minecraft.core.HolderLookup;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.world.entity.player.Inventory;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.inventory.AbstractContainerMenu;
import net.minecraft.world.level.block.state.BlockState;
import net.neoforged.neoforge.common.ModConfigSpec;
import org.jetbrains.annotations.Nullable;

// 原作每刻在周围 3×3×3 里查光束实体；这里由棱镜直接调 illuminate，几道光束重叠取较长的那段，同原作不叠加。
// 原作 Balance 用 getInt() 读，1.5 会变成 1，这里是 double；容量 10 万是原作 GENERATOR_MAX_MRU_GENERIC × 10。
public class SunRayAbsorberBlockEntity extends MRUBlockEntity {

    public static final class Config {
        public static ModConfigSpec.IntValue maxMRU;
        public static ModConfigSpec.DoubleValue balance;
        public static ModConfigSpec.IntValue mruGenerated;

        public static void define(ModConfigSpec.Builder builder) {
            builder.push("sun_ray_absorber");
            maxMRU = builder.defineInRange("max_mru", ECConfig.GENERATOR_MAX_MRU * 10, 1, Integer.MAX_VALUE);
            balance = builder.comment("Balance of the MRU produced (2.0 = chaos).", "产出 MRU 的平衡值（2.0 为混沌）")
                    .defineInRange("balance", 2D, 0D, 2D);
            mruGenerated = builder.comment("MRU per tick while a solar beam hits the absorber.", "被太阳光束照到时每刻的产量")
                    .defineInRange("mru_generated", 500, 0, 1_000_000);
            builder.pop();
        }
    }

    private static final String TAG_LIT = "lit_ticks";

    private int litTicks;

    private boolean generatedThisTick;

    public SunRayAbsorberBlockEntity(BlockPos pos, BlockState state) {
        super(ECSolar.SUN_RAY_ABSORBER_BE.get(), pos, state, () -> ECConfig.get(Config.maxMRU), 0);
    }

    @Override
    protected boolean hasBoundGemSlot() {
        return false;
    }

    @Override
    protected void serverTick() {
        mru.setBalance((float) ECConfig.get(Config.balance));
        generatedThisTick = false;
        if (level == null || litTicks <= 0) {
            return;
        }
        litTicks--;
        if (!neighborPowered()) {
            generatedThisTick = mru.addMRU(ECConfig.get(Config.mruGenerated), true) > 0;
        }
        if (litTicks == 0) {
            level.blockEntityChanged(worldPosition);
        }
    }

    public void illuminate(int ticks) {
        if (ticks > litTicks) {
            litTicks = ticks;
            if (level != null && !level.isClientSide) {
                level.blockEntityChanged(worldPosition);
            }
        }
    }

    public boolean isLit() {
        return litTicks > 0;
    }

    public int getLitTicks() {
        return litTicks;
    }

    public int getGeneration() {
        return ECConfig.get(Config.mruGenerated);
    }

    @Override
    protected void saveAdditional(CompoundTag tag, HolderLookup.Provider registries) {
        super.saveAdditional(tag, registries);
        tag.putInt(TAG_LIT, litTicks);
    }

    @Override
    public void loadAdditional(CompoundTag tag, HolderLookup.Provider registries) {
        super.loadAdditional(tag, registries);
        // 一道光束最多 20 刻，坏数据不能让它一直亮着
        litTicks = Math.max(0, Math.min(SolarPrismBlockEntity.BEAM_DURATION, tag.getInt(TAG_LIT)));
    }

    @Override
    public @Nullable AbstractContainerMenu createMenu(int id, Inventory inventory, Player player) {
        return new SunRayAbsorberMenu(id, inventory, this);
    }

    @Override
    protected boolean ambientWorking() {
        return generatedThisTick;
    }

    @Override
    protected MachineAmbience.Profile ambience() {
        return MachineAmbiences.SUN_RAY;
    }
}
