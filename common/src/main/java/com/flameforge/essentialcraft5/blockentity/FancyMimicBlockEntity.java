package com.flameforge.essentialcraft5.blockentity;

import com.flameforge.essentialcraft5.registry.ECDecorations;
import net.minecraft.core.BlockPos;
import net.minecraft.world.level.block.state.BlockState;

// 16 种花纹拟态共用这一个类型，其余全部继承 MimicBlockEntity
public class FancyMimicBlockEntity extends MimicBlockEntity {

    public FancyMimicBlockEntity(BlockPos pos, BlockState state) {
        super(ECDecorations.FANCY_MIMIC_BE.get(), pos, state);
    }
}
