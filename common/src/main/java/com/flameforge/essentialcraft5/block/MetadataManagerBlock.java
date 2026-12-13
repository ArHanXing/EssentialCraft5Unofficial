package com.flameforge.essentialcraft5.block;

import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.util.Mth;
import net.minecraft.util.RandomSource;
import net.minecraft.world.item.context.BlockPlaceContext;
import net.minecraft.world.level.BlockGetter;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.LevelAccessor;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Mirror;
import net.minecraft.world.level.block.Rotation;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.StateDefinition;
import net.minecraft.world.level.block.state.properties.BlockStateProperties;
import net.minecraft.world.level.block.state.properties.DirectionProperty;
import net.minecraft.world.level.block.state.properties.IntegerProperty;
import net.minecraft.world.level.block.state.properties.Property;
import org.jetbrains.annotations.Nullable;

import java.util.List;

// 1.20 没有 metadata，改取前方方块状态里按 PRIORITY 第一个整数属性的原值，超过 15 按 15；小麦熟了是 7，和 1.12 一样。
// 原作不会自己刷新，这里照原版侦测器，前方变了排计划刻重算；去掉原作把邻居更新转发给另外五个邻居的写法，会连锁放大。
// 只读紧挨着的一格：计划刻只在 tick 中的区块跑，紧挨的格子一定已加载。
// 不当红石导体，同原版侦测器、红石块，被强充能也不往外传。
public class MetadataManagerBlock extends Block {

    public static final DirectionProperty FACING = BlockStateProperties.FACING;
    public static final IntegerProperty POWER = BlockStateProperties.POWER;

    // 同原版侦测器
    public static final int UPDATE_DELAY = 2;

    // 好几个整数属性时取排在前面的，例如海龟蛋有 eggs 和 hatch，取蛋的个数
    public static final List<String> PRIORITY = List.of(
            "age", "level", "bites", "candles", "pickles", "eggs", "hatch", "layers", "moisture", "honey_level",
            "charges", "power", "delay", "note", "distance", "stage", "dusted", "flower_amount", "rotation");

    public MetadataManagerBlock(Properties properties) {
        super(properties);
        registerDefaultState(stateDefinition.any().setValue(FACING, Direction.NORTH).setValue(POWER, 0));
    }

    public static int valueOf(BlockState front) {
        IntegerProperty best = null;
        int bestRank = Integer.MAX_VALUE;
        for (Property<?> property : front.getProperties()) {
            if (property instanceof IntegerProperty integer) {
                int rank = PRIORITY.indexOf(integer.getName());
                if (rank >= 0 && rank < bestRank) {
                    best = integer;
                    bestRank = rank;
                }
            }
        }
        return best == null ? 0 : Mth.clamp(front.getValue(best), 0, 15);
    }

    public static Direction facing(BlockState state) {
        return state.getValue(FACING);
    }

    @Override
    protected void createBlockStateDefinition(StateDefinition.Builder<Block, BlockState> builder) {
        builder.add(FACING, POWER);
    }

    @Override
    public @Nullable BlockState getStateForPlacement(BlockPlaceContext context) {
        Direction facing = FacingRule.CLICKED_FACE.apply(context);
        BlockState front = context.getLevel().getBlockState(context.getClickedPos().relative(facing));
        return defaultBlockState().setValue(FACING, facing).setValue(POWER, valueOf(front));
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

    private void scheduleRecheck(LevelAccessor level, BlockPos pos) {
        if (!level.isClientSide() && !level.getBlockTicks().hasScheduledTick(pos, this)) {
            level.scheduleTick(pos, this, UPDATE_DELAY);
        }
    }

    @SuppressWarnings("deprecation")
    @Override
    public BlockState updateShape(BlockState state, Direction direction, BlockState neighborState, LevelAccessor level,
                                  BlockPos pos, BlockPos neighborPos) {
        if (direction == state.getValue(FACING)) {
            scheduleRecheck(level, pos);
        }
        return super.updateShape(state, direction, neighborState, level, pos, neighborPos);
    }

    // 兜底：活塞推拉这类跳过形状更新、只发邻居更新的改动
    @SuppressWarnings("deprecation")
    @Override
    public void neighborChanged(BlockState state, Level level, BlockPos pos, Block block, BlockPos fromPos, boolean isMoving) {
        if (fromPos.equals(pos.relative(state.getValue(FACING)))) {
            scheduleRecheck(level, pos);
        }
        super.neighborChanged(state, level, pos, block, fromPos, isMoving);
    }

    /** 刚放下、被换上（/setblock、结构、别的方式）时也算一次 */
    @SuppressWarnings("deprecation")
    @Override
    public void onPlace(BlockState state, Level level, BlockPos pos, BlockState oldState, boolean isMoving) {
        super.onPlace(state, level, pos, oldState, isMoving);
        if (!state.is(oldState.getBlock())) {
            scheduleRecheck(level, pos);
        }
    }

    @SuppressWarnings("deprecation")
    @Override
    public void tick(BlockState state, ServerLevel level, BlockPos pos, RandomSource random) {
        int value = valueOf(level.getBlockState(pos.relative(state.getValue(FACING))));
        if (value != state.getValue(POWER)) {
            level.setBlock(pos, state.setValue(POWER, value), Block.UPDATE_ALL);
        }
    }

    @SuppressWarnings("deprecation")
    @Override
    public boolean isSignalSource(BlockState state) {
        return true;
    }

    // direction 是来问的那一格指向本方块的方向，前方那格来问时是 FACING 的反方向
    @SuppressWarnings("deprecation")
    @Override
    public int getSignal(BlockState state, BlockGetter level, BlockPos pos, Direction direction) {
        return direction == state.getValue(FACING).getOpposite() ? 0 : state.getValue(POWER);
    }

    // Forge 传来的 direction 是红石线指向本方块的方向，前方的红石线是 FACING 的反方向；null（红石线爬墙时问头顶的方块）不连
    @Override
    public boolean canConnectRedstone(BlockState state, BlockGetter level, BlockPos pos, @Nullable Direction direction) {
        return direction != null && direction != state.getValue(FACING).getOpposite();
    }
}
