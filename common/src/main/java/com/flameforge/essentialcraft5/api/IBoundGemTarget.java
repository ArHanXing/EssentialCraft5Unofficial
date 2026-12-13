package com.flameforge.essentialcraft5.api;

import net.minecraft.core.BlockPos;
import net.minecraft.world.level.BlockGetter;
import net.minecraft.world.level.block.state.BlockState;

/** 多格方块用：绑定宝石点在这个方块上时实际记下哪个坐标，比如射线塔点上半格要记下半格。 */
public interface IBoundGemTarget {

    /** @return 宝石要记下的坐标，一般是存 MRU 的那一格 */
    BlockPos boundGemTarget(BlockGetter level, BlockPos pos, BlockState state);
}
