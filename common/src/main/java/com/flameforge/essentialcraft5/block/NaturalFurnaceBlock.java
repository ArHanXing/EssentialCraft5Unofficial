package com.flameforge.essentialcraft5.block;

import com.flameforge.essentialcraft5.blockentity.NaturalFurnaceBlockEntity;
import com.flameforge.essentialcraft5.registry.ECGenerators;
import net.minecraft.world.level.block.entity.BlockEntityType;

// 不碰世界里的方块，所以不需要主人：谁放的、怎么放的都照常工作
public class NaturalFurnaceBlock extends MachineBlock<NaturalFurnaceBlockEntity> {

    public NaturalFurnaceBlock(Properties properties) {
        super(properties, true);
    }

    @Override
    protected BlockEntityType<NaturalFurnaceBlockEntity> blockEntityType() {
        return ECGenerators.NATURAL_FURNACE_BE.get();
    }
}
