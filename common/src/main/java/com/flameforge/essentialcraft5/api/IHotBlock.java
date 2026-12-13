package com.flameforge.essentialcraft5.api;

import net.minecraft.core.BlockPos;
import net.minecraft.world.level.BlockGetter;
import net.minecraft.world.level.block.state.BlockState;

/**
 * 热力产能器的热源：产能器把东南西北相隔一格的四个方块的系数连乘，再乘基础产量。
 * 原版方块的系数写死在 HeatGeneratorBlockEntity 里，别的方块实现本接口给出自己的系数。
 */
public interface IHotBlock {

    /** @return 产量乘数（1 表示不衰减） */
    float getHeatModifier(BlockGetter level, BlockPos pos, BlockState state);
}
