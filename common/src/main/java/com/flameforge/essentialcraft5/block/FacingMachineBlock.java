package com.flameforge.essentialcraft5.block;

import com.flameforge.essentialcraft5.blockentity.MRUBlockEntity;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.context.BlockPlaceContext;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Mirror;
import net.minecraft.world.level.block.Rotation;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.entity.BlockEntityTicker;
import net.minecraft.world.level.block.entity.BlockEntityType;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.StateDefinition;
import net.minecraft.world.level.block.state.properties.BlockStateProperties;
import net.minecraft.world.level.block.state.properties.DirectionProperty;
import net.minecraft.world.phys.BlockHitResult;
import org.jetbrains.annotations.Nullable;

// 魔力漏斗的红石是有信号就停的电平开关，不吃上升沿；要上升沿的用 FacingPulseMachineBlock
public abstract class FacingMachineBlock<E extends MRUBlockEntity> extends MachineBlock<E> {

    public static final DirectionProperty FACING = BlockStateProperties.FACING;

    private final FacingRule rule;
    private final boolean ticking;

    protected FacingMachineBlock(Properties properties, boolean transmitsSkylight, FacingRule rule, boolean ticking) {
        super(properties, transmitsSkylight);
        this.rule = rule;
        this.ticking = ticking;
        registerDefaultState(stateDefinition.any().setValue(FACING, Direction.NORTH));
    }

    public static Direction facing(BlockState state) {
        return state.hasProperty(FACING) ? state.getValue(FACING) : Direction.NORTH;
    }

    public FacingRule facingRule() {
        return rule;
    }

    public boolean isTicking() {
        return ticking;
    }

    protected Direction facingFor(BlockPlaceContext context) {
        return rule.apply(context);
    }

    protected boolean showsOwnerStatus() {
        return !opensMenu();
    }

    @Override
    protected void createBlockStateDefinition(StateDefinition.Builder<Block, BlockState> builder) {
        super.createBlockStateDefinition(builder);
        builder.add(FACING);
    }

    @Override
    public @Nullable BlockState getStateForPlacement(BlockPlaceContext context) {
        return defaultBlockState().setValue(FACING, facingFor(context));
    }

    @SuppressWarnings("deprecation")
    @Override
    public BlockState rotate(BlockState state, Rotation rotation) {
        return state.setValue(FACING, rotation.rotate(state.getValue(FACING)));
    }

    @SuppressWarnings("deprecation")
    @Override
    public BlockState mirror(BlockState state, Mirror mirror) {
        return state.rotate(mirror.getRotation(state.getValue(FACING)));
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
}
