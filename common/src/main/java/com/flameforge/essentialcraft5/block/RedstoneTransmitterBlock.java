package com.flameforge.essentialcraft5.block;

import com.flameforge.essentialcraft5.blockentity.RedstoneTransmitterBlockEntity;
import com.flameforge.essentialcraft5.registry.ECRedstoneTools;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.world.level.BlockGetter;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.entity.BlockEntityType;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.StateDefinition;
import net.minecraft.world.level.block.state.properties.BlockStateProperties;
import net.minecraft.world.level.block.state.properties.IntegerProperty;
import net.minecraft.world.phys.shapes.CollisionContext;
import net.minecraft.world.phys.shapes.Shapes;
import net.minecraft.world.phys.shapes.VoxelShape;

import java.util.EnumMap;
import java.util.Map;

// 输出存进方块状态 POWER，getSignal 只读自己：原作每次被问都去读远处的方块，1.12 读没加载的区块会同步加载，还不判方块实体为空。
// 瞬间挖掉、空手也掉，照原版红石火把（原作 ROCK 材质空手挖不掉落，丢东西）；forceSolidOn 挡液体；支撑的方块没了也不掉，照原作。
public class RedstoneTransmitterBlock extends FacingMachineBlock<RedstoneTransmitterBlockEntity> {

    public static final IntegerProperty POWER = BlockStateProperties.POWER;

    // 取模型 cube_0 与 cube_1/2 的外包
    private static final Map<Direction, VoxelShape> SHAPES = new EnumMap<>(Direction.class);

    static {
        for (Direction facing : Direction.values()) {
            SHAPES.put(facing, Shapes.or(
                    attachedBox(facing, 3.2D, 12.8D, 0D, 3.2D),
                    attachedBox(facing, 6D, 10D, 3.2D, 10D)));
        }
    }

    public RedstoneTransmitterBlock(Properties properties) {
        super(properties, true, FacingRule.CLICKED_FACE_OPPOSITE, true);
        registerDefaultState(defaultBlockState().setValue(POWER, 0));
    }

    private static VoxelShape attachedBox(Direction facing, double lo, double hi, double near, double far) {
        double d0 = facing.getAxisDirection() == Direction.AxisDirection.NEGATIVE ? near : 16D - far;
        double d1 = facing.getAxisDirection() == Direction.AxisDirection.NEGATIVE ? far : 16D - near;
        return switch (facing.getAxis()) {
            case X -> Block.box(d0, lo, lo, d1, hi, hi);
            case Y -> Block.box(lo, d0, lo, hi, d1, hi);
            case Z -> Block.box(lo, lo, d0, hi, hi, d1);
        };
    }

    @Override
    protected BlockEntityType<RedstoneTransmitterBlockEntity> blockEntityType() {
        return ECRedstoneTools.REDSTONE_TRANSMITTER_BE.get();
    }

    @Override
    protected void createBlockStateDefinition(StateDefinition.Builder<Block, BlockState> builder) {
        super.createBlockStateDefinition(builder);
        builder.add(POWER);
    }

    @SuppressWarnings("deprecation")
    @Override
    public VoxelShape getShape(BlockState state, BlockGetter level, BlockPos pos, CollisionContext context) {
        return SHAPES.get(facing(state));
    }

    @SuppressWarnings("deprecation")
    @Override
    public boolean isSignalSource(BlockState state) {
        return true;
    }

    @SuppressWarnings("deprecation")
    @Override
    public int getSignal(BlockState state, BlockGetter level, BlockPos pos, Direction direction) {
        return state.getValue(POWER);
    }
}
