package com.flameforge.essentialcraft5.blockentity.creative;

import com.flameforge.essentialcraft5.api.ECCapabilities;
import com.flameforge.essentialcraft5.api.IESPEHandler;
import com.flameforge.essentialcraft5.blockentity.CreativeESPEStorageBlockEntity;
import com.flameforge.essentialcraft5.blockentity.MRUBlockEntity;
import com.flameforge.essentialcraft5.espe.ESPETransfer;
import com.flameforge.essentialcraft5.registry.ECCreative;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.world.entity.player.Inventory;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.inventory.AbstractContainerMenu;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraftforge.common.capabilities.Capability;
import net.minecraftforge.common.util.LazyOptional;
import org.jetbrains.annotations.NotNull;
import org.jetbrains.annotations.Nullable;

// 档位同创造 ESPE 源、比任何机器都高，放在米斯莱熔炉抽 ESPE 的位置上照样能用
public class InfiniteESPESourceBlockEntity extends MRUBlockEntity {

    public static final int RADIUS = 8;
    public static final int INTERVAL = 20;
    public static final int MAX_FILLED = 32;
    public static final int MAX_EXAMINED = 512;
    /** 对外报的存量和上限：比任何机器的上限都大，又是有限数（别人算「上限 − 存量」不会得到 NaN） */
    public static final double INFINITE_ESPE = 1_000_000_000D;

    private final InfiniteESPEHandler infinite = new InfiniteESPEHandler();
    private LazyOptional<IESPEHandler> infiniteCap = LazyOptional.of(() -> infinite);
    private final CreativeScan.Cursor cursor = new CreativeScan.Cursor();
    private int cooldown = INTERVAL;
    private int lastFilled;

    public InfiniteESPESourceBlockEntity(BlockPos pos, BlockState state) {
        super(ECCreative.INFINITE_ESPE_SOURCE_BE.get(), pos, state, () -> 0, 0);
    }

    @Override
    protected boolean hasBoundGemSlot() {
        return false;
    }

    @Override
    protected void serverTick() {
        if (--cooldown <= 0) {
            cooldown = INTERVAL;
            lastFilled = refillAround();
        }
    }

    @Override
    protected void clientTick() {
        if (level != null && innerRotation % 16 == 8) {
            level.addParticle(ParticleTypes.PORTAL,
                    worldPosition.getX() + 0.5D, worldPosition.getY() + 1.1D, worldPosition.getZ() + 0.5D,
                    (level.random.nextDouble() - 0.5D) * 0.6D, 0.1D, (level.random.nextDouble() - 0.5D) * 0.6D);
        }
    }

    public int refillAround() {
        if (level == null || level.isClientSide) {
            return 0;
        }
        var targets = CreativeScan.collect(level, worldPosition, RADIUS, MAX_EXAMINED, this::targetOf);
        return cursor.serve(targets, MAX_FILLED, target ->
                ESPETransfer.pull(level, target.pos(), target.handler(), worldPosition) > 0D);
    }

    @Nullable
    private Target targetOf(BlockEntity blockEntity) {
        if (blockEntity instanceof InfiniteESPESourceBlockEntity) {
            return null;
        }
        BlockPos pos = blockEntity.getBlockPos();
        IESPEHandler handler = blockEntity.getCapability(ECCapabilities.ESPE, ESPETransfer.sideFacing(pos, worldPosition)).orElse(null);
        return handler == null ? null : new Target(pos, handler);
    }

    private record Target(BlockPos pos, IESPEHandler handler) {
    }

    public int getLastFilled() {
        return lastFilled;
    }

    public IESPEHandler infiniteHandler() {
        return infinite;
    }

    @Override
    public @NotNull <T> LazyOptional<T> getCapability(@NotNull Capability<T> cap, @Nullable Direction side) {
        if (cap == ECCapabilities.ESPE && !isRemoved()) {
            return infiniteCap.cast();
        }
        return super.getCapability(cap, side);
    }

    @Override
    public void invalidateCaps() {
        super.invalidateCaps();
        infiniteCap.invalidate();
    }

    @Override
    public void reviveCaps() {
        super.reviveCaps();
        infiniteCap = LazyOptional.of(() -> infinite);
    }

    @Override
    public @Nullable AbstractContainerMenu createMenu(int id, Inventory inventory, Player player) {
        return null;
    }

    public static final class InfiniteESPEHandler implements IESPEHandler {

        @Override
        public double getMaxESPE() {
            return INFINITE_ESPE;
        }

        @Override
        public double getESPE() {
            return INFINITE_ESPE;
        }

        @Override
        public void setESPE(double amount) {
        }

        @Override
        public double addESPE(double amount, boolean doAdd) {
            return amount > 0D && Double.isFinite(amount) ? amount : 0D;
        }

        @Override
        public double extractESPE(double amount, boolean doExtract) {
            return amount > 0D && Double.isFinite(amount) ? Math.min(amount, INFINITE_ESPE) : 0D;
        }

        @Override
        public int getTier() {
            return CreativeESPEStorageBlockEntity.ESPE_TIER;
        }
    }
}
