package com.flameforge.essentialcraft5.block;

import net.minecraft.core.BlockPos;
import net.minecraft.world.level.BlockGetter;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.shapes.CollisionContext;
import net.minecraft.world.phys.shapes.VoxelShape;

// 原作不要求下面有支撑，下面挖掉照样悬空，这里一致；原作 isFullCube=false，精准采集也不掉方块本身
public class DropsClusterBlock extends Block {

    private static final VoxelShape SHAPE = Block.box(0, 0, 0, 16, 1.6, 16);

    public DropsClusterBlock(Properties properties) {
        super(properties);
    }

    @SuppressWarnings("deprecation")
    @Override
    public VoxelShape getShape(BlockState state, BlockGetter level, BlockPos pos, CollisionContext context) {
        return SHAPE;
    }
}
