package com.flameforge.essentialcraft5.block;

import com.flameforge.essentialcraft5.blockentity.RadiatingChamberBlockEntity;
import com.flameforge.essentialcraft5.registry.ECRadiatingChamber;
import net.minecraft.world.level.block.entity.BlockEntityType;

// 原作不透光度 0，所以透天空光
public class RadiatingChamberBlock extends MachineBlock<RadiatingChamberBlockEntity> {

    public RadiatingChamberBlock(Properties properties) {
        super(properties, true);
    }

    @Override
    protected BlockEntityType<RadiatingChamberBlockEntity> blockEntityType() {
        return ECRadiatingChamber.RADIATING_CHAMBER_BE.get();
    }
}
