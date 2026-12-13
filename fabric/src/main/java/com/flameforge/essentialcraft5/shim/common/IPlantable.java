package com.flameforge.essentialcraft5.shim.common;

import net.minecraft.core.BlockPos;
import net.minecraft.world.level.BlockGetter;
import net.minecraft.world.level.block.state.BlockState;

public interface IPlantable {
    BlockState getPlant(BlockGetter level, BlockPos pos);
}
