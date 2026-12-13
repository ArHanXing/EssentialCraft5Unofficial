package com.flameforge.essentialcraft5.block;

import com.flameforge.essentialcraft5.blockentity.UltraHeatGeneratorBlockEntity;
import com.flameforge.essentialcraft5.registry.ECUltraGenerators;
import net.minecraft.world.level.block.entity.BlockEntityType;

public class UltraHeatGeneratorBlock extends MachineBlock<UltraHeatGeneratorBlockEntity> {

    public UltraHeatGeneratorBlock(Properties properties) {
        super(properties, true);
    }

    @Override
    protected BlockEntityType<UltraHeatGeneratorBlockEntity> blockEntityType() {
        return ECUltraGenerators.ULTRA_HEAT_GENERATOR_BE.get();
    }
}
