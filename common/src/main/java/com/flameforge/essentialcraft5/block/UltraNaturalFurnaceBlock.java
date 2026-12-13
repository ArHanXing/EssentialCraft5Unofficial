package com.flameforge.essentialcraft5.block;

import com.flameforge.essentialcraft5.blockentity.UltraNaturalFurnaceBlockEntity;
import com.flameforge.essentialcraft5.registry.ECUltraGenerators;
import net.minecraft.world.level.block.entity.BlockEntityType;

// 原作 BlockUltraFlowerBurner。不碰世界里的方块，所以不需要主人
public class UltraNaturalFurnaceBlock extends MachineBlock<UltraNaturalFurnaceBlockEntity> {

    public UltraNaturalFurnaceBlock(Properties properties) {
        super(properties, true);
    }

    @Override
    protected BlockEntityType<UltraNaturalFurnaceBlockEntity> blockEntityType() {
        return ECUltraGenerators.ULTRA_NATURAL_FURNACE_BE.get();
    }
}
