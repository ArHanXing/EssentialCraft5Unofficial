package com.flameforge.essentialcraft5.block;

import com.flameforge.essentialcraft5.blockentity.MRUBlockEntity;
import com.flameforge.essentialcraft5.enrichment.EnrichmentControllers;
import net.minecraft.core.BlockPos;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.entity.BlockEntityTicker;
import net.minecraft.world.level.block.entity.BlockEntityType;
import net.minecraft.world.level.block.state.BlockState;
import org.jetbrains.annotations.Nullable;

import java.util.function.Supplier;

public class EnrichmentMachineBlock<E extends MRUBlockEntity> extends MachineBlock<E> {

    private final Supplier<BlockEntityType<E>> type;
    private final boolean ticking;

    // 状态检测器只在界面打开时被读数，不用 tick
    public EnrichmentMachineBlock(Properties properties, Supplier<BlockEntityType<E>> type, boolean ticking) {
        super(properties, false);
        this.type = type;
        this.ticking = ticking;
    }

    @Override
    protected BlockEntityType<E> blockEntityType() {
        return type.get();
    }

    @Override
    public @Nullable <T extends BlockEntity> BlockEntityTicker<T> getTicker(Level level, BlockState state, BlockEntityType<T> blockEntityType) {
        return ticking ? super.getTicker(level, state, blockEntityType) : null;
    }

    @SuppressWarnings("deprecation")
    @Override
    public void onPlace(BlockState state, Level level, BlockPos pos, BlockState oldState, boolean movedByPiston) {
        super.onPlace(state, level, pos, oldState, movedByPiston);
        if (!level.isClientSide && !oldState.is(state.getBlock())) {
            EnrichmentControllers.notifyChanged(level, pos);
        }
    }

    @SuppressWarnings("deprecation")
    @Override
    public void onRemove(BlockState state, Level level, BlockPos pos, BlockState newState, boolean movedByPiston) {
        if (!state.is(newState.getBlock())) {
            EnrichmentPartBlock.removed(level, pos);
        }
        super.onRemove(state, level, pos, newState, movedByPiston);
    }
}
