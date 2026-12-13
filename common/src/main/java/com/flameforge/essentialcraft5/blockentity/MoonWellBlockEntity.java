package com.flameforge.essentialcraft5.blockentity;

import com.flameforge.essentialcraft5.ambience.MachineAmbience;
import com.flameforge.essentialcraft5.ambience.MachineAmbiences;
import com.flameforge.essentialcraft5.config.ECConfig;
import com.flameforge.essentialcraft5.menu.MoonWellMenu;
import com.flameforge.essentialcraft5.registry.ECBlockEntities;
import net.minecraft.core.BlockPos;
import net.minecraft.world.entity.player.Inventory;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.inventory.AbstractContainerMenu;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraftforge.common.ForgeConfigSpec;
import org.jetbrains.annotations.Nullable;

// 月相系数 |1 − 月相 × 0.25|、高度系数 1 − y / 最大高度，同原作。
// 高度系数夹在 [0, 1]：原作 y 超过最大高度时只把系数置 0、没乘进产量，80 格以上反而满产；
// 1.20.1 能到 y=-64，不夹的话深坑底部会超过原作的上限。平衡值每 tick 按配置设，改配置即时生效。
public class MoonWellBlockEntity extends MRUBlockEntity {

    public static final class Config {
        public static ForgeConfigSpec.IntValue maxMRU;
        public static ForgeConfigSpec.DoubleValue balance;
        public static ForgeConfigSpec.DoubleValue mruGenerated;
        public static ForgeConfigSpec.IntValue maxHeight;

        public static void define(ForgeConfigSpec.Builder builder) {
            builder.push("moon_well");
            maxMRU = builder.defineInRange("max_mru", ECConfig.GENERATOR_MAX_MRU, 1, Integer.MAX_VALUE);
            balance = builder.defineInRange("balance", 1D, 0D, 2D);
            mruGenerated = builder.comment("MRU per tick at full moon and y=0; scaled down by moon phase and height.",
                            "满月、y=0 时每 tick 的产量，按月相和高度衰减")
                    .defineInRange("max_mru_generated", 60D, 0D, 1_000_000D);
            maxHeight = builder.comment("No MRU at or above this height.", "达到这个高度就不再产出")
                    .defineInRange("max_height", 80, 1, 4096);
            builder.pop();
        }
    }

    private boolean generatedThisTick;

    public MoonWellBlockEntity(BlockPos pos, BlockState state) {
        super(ECBlockEntities.MOON_WELL.get(), pos, state, () -> ECConfig.get(Config.maxMRU), 0);
    }

    @Override
    protected boolean hasBoundGemSlot() {
        return false;
    }

    @Override
    protected void serverTick() {
        mru.setBalance((float) ECConfig.get(Config.balance));
        generatedThisTick = false;
        if (level == null || neighborPowered()) {
            return;
        }
        int generated = (int) potentialGeneration(level, worldPosition);
        if (generated > 0 && canGenerate(level, worldPosition)) {
            generatedThisTick = mru.addMRU(generated, true) > 0;
        }
    }

    public static double potentialGeneration(Level level, BlockPos pos) {
        int moonPhase = level.getMoonPhase();
        double moonFactor = Math.abs(1D - moonPhase * 0.25D);
        int maxHeight = ECConfig.get(Config.maxHeight);
        double heightFactor = pos.getY() >= maxHeight ? 0D : Math.min(1D, 1D - (double) pos.getY() / maxHeight);
        return ECConfig.get(Config.mruGenerated) * moonFactor * heightFactor;
    }

    public static boolean canGenerate(Level level, BlockPos pos) {
        return level.getMoonPhase() != 4 && !level.isDay() && level.canSeeSky(pos.above());
    }

    @Override
    public @Nullable AbstractContainerMenu createMenu(int id, Inventory inventory, Player player) {
        return new MoonWellMenu(id, inventory, this);
    }

    @Override
    protected boolean ambientWorking() {
        return generatedThisTick;
    }

    @Override
    protected MachineAmbience.Profile ambience() {
        return MachineAmbiences.MOON_WELL;
    }
}
