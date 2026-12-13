package com.flameforge.essentialcraft5.block;

import com.flameforge.essentialcraft5.blockentity.MRUBlockEntity;
import net.minecraft.core.BlockPos;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.util.RandomSource;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.context.BlockPlaceContext;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.entity.BlockEntityTicker;
import net.minecraft.world.level.block.entity.BlockEntityType;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.StateDefinition;
import net.minecraft.world.level.block.state.properties.BooleanProperty;
import net.minecraft.world.phys.BlockHitResult;
import org.jetbrains.annotations.Nullable;

// ticking：MachineBlock#getTicker 对所有机器都返回 tickServer，纯脉冲、不从绑定宝石拉 MRU 的传 false，不白 tick。
// 不 tick 的机器 MRUBlockEntity 的物品栏变了发更新包不会自动发生（它在 tick 末尾做），要同步就自己 sendBlockUpdated。
public abstract class PulseMachineBlock<E extends MRUBlockEntity> extends MachineBlock<E> {

    public static final BooleanProperty TRIGGERED = RedstonePulse.TRIGGERED;

    private final boolean ticking;

    protected PulseMachineBlock(Properties properties, boolean transmitsSkylight, boolean ticking) {
        super(properties, transmitsSkylight);
        this.ticking = ticking;
        registerDefaultState(stateDefinition.any().setValue(TRIGGERED, false));
    }

    public boolean isTicking() {
        return ticking;
    }

    protected boolean showsOwnerStatus() {
        return !opensMenu();
    }

    @Override
    protected void createBlockStateDefinition(StateDefinition.Builder<Block, BlockState> builder) {
        super.createBlockStateDefinition(builder);
        builder.add(TRIGGERED);
    }

    @Override
    public @Nullable BlockState getStateForPlacement(BlockPlaceContext context) {
        return RedstonePulse.placementState(defaultBlockState(), context);
    }

    @Override
    public @Nullable <T extends BlockEntity> BlockEntityTicker<T> getTicker(Level level, BlockState state, BlockEntityType<T> type) {
        return ticking ? super.getTicker(level, state, type) : null;
    }

    @SuppressWarnings("deprecation")
    @Override
    public InteractionResult use(BlockState state, Level level, BlockPos pos, Player player, InteractionHand hand, BlockHitResult hit) {
        if (showsOwnerStatus()) {
            return MachineOwnerStatus.use(level, pos, player, hand);
        }
        return super.use(state, level, pos, player, hand, hit);
    }

    @SuppressWarnings("deprecation")
    @Override
    public void onPlace(BlockState state, Level level, BlockPos pos, BlockState oldState, boolean movedByPiston) {
        super.onPlace(state, level, pos, oldState, movedByPiston);
        RedstonePulse.onPlace(state, level, pos, oldState);
    }

    @SuppressWarnings("deprecation")
    @Override
    public void neighborChanged(BlockState state, Level level, BlockPos pos, Block neighbor, BlockPos neighborPos, boolean movedByPiston) {
        super.neighborChanged(state, level, pos, neighbor, neighborPos, movedByPiston);
        RedstonePulse.neighborChanged(state, level, pos);
    }

    @SuppressWarnings("deprecation")
    @Override
    public void tick(BlockState state, ServerLevel level, BlockPos pos, RandomSource random) {
        RedstonePulse.tick(state, level, pos);
    }
}
