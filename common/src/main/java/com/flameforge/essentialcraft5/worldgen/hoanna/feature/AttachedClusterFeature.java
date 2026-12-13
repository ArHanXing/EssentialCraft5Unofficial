package com.flameforge.essentialcraft5.worldgen.hoanna.feature;

import com.mojang.serialization.Codec;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.util.RandomSource;
import net.minecraft.world.level.WorldGenLevel;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.properties.BlockStateProperties;
import net.minecraft.world.level.levelgen.feature.Feature;
import net.minecraft.world.level.levelgen.feature.FeaturePlaceContext;
import net.minecraft.world.level.levelgen.feature.configurations.SimpleBlockConfiguration;
import net.minecraft.world.level.material.Fluids;

import java.util.ArrayList;
import java.util.List;

public class AttachedClusterFeature extends Feature<SimpleBlockConfiguration> {

    public AttachedClusterFeature(Codec<SimpleBlockConfiguration> codec) {
        super(codec);
    }

    @Override
    public boolean place(FeaturePlaceContext<SimpleBlockConfiguration> context) {
        WorldGenLevel level = context.level();
        BlockPos pos = context.origin();
        BlockState state = context.config().toPlace().getState(context.random(), pos);
        return placeAttached(level, pos, state, context.random());
    }

    public static boolean placeAttached(WorldGenLevel level, BlockPos pos, BlockState state, RandomSource random) {
        if (!state.hasProperty(BlockStateProperties.FACING)) {
            return false;
        }
        BlockState current = level.getBlockState(pos);
        boolean water = current.is(Blocks.WATER) && current.getFluidState().is(Fluids.WATER) && current.getFluidState().isSource();
        if (!current.isAir() && !water) {
            return false;
        }
        Direction facing = attachFacing(level, pos, random);
        if (facing == null) {
            return false;
        }
        BlockState placed = state.setValue(BlockStateProperties.FACING, facing);
        placed = HoannaFeatureBlocks.with(placed, BlockStateProperties.WATERLOGGED, water);
        if (!placed.canSurvive(level, pos)) {
            return false;
        }
        return level.setBlock(pos, placed, FeatureSupport.FLAGS);
    }

    public static Direction attachFacing(WorldGenLevel level, BlockPos pos, RandomSource random) {
        if (sturdy(level, pos, Direction.DOWN)) {
            return Direction.UP;
        }
        List<Direction> sides = new ArrayList<>(Direction.Plane.HORIZONTAL.stream().toList());
        for (int i = sides.size() - 1; i > 0; i--) {
            int j = random.nextInt(i + 1);
            Direction swap = sides.get(i);
            sides.set(i, sides.get(j));
            sides.set(j, swap);
        }
        for (Direction side : sides) {
            if (sturdy(level, pos, side)) {
                return side.getOpposite();
            }
        }
        return sturdy(level, pos, Direction.UP) ? Direction.DOWN : null;
    }

    private static boolean sturdy(WorldGenLevel level, BlockPos pos, Direction direction) {
        BlockPos neighbour = pos.relative(direction);
        return level.getBlockState(neighbour).isFaceSturdy(level, neighbour, direction.getOpposite());
    }
}
