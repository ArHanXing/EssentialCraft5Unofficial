package com.flameforge.essentialcraft5.api;

import net.minecraft.core.BlockPos;
import net.minecraft.world.level.BlockGetter;
import net.minecraft.world.level.block.state.BlockState;

/**
 * 冷凝器的冷源：冷凝器把周围 7×7×7 的冷值加起来，向下取整就是每 tick 产量。
 * 原版方块的冷值写死在 ColdDistillatorBlockEntity 里，实现了本接口的方块以接口的值为准。
 */
public interface IColdBlock {

    /** @return 这个方块给冷凝器贡献的每 tick 产量（可以是小数，累加后才取整） */
    float getColdModifier(BlockGetter level, BlockPos pos, BlockState state);
}
