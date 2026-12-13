package com.flameforge.essentialcraft5.block;

import com.flameforge.essentialcraft5.blockentity.ChargingChamberBlockEntity;
import com.flameforge.essentialcraft5.registry.ECBlockEntities;
import net.minecraft.world.level.block.entity.BlockEntityType;

public class ChargingChamberBlock extends MachineBlock<ChargingChamberBlockEntity> {

    public ChargingChamberBlock(Properties properties) {
        super(properties, true);
    }

    @Override
    protected BlockEntityType<ChargingChamberBlockEntity> blockEntityType() {
        return ECBlockEntities.CHARGING_CHAMBER.get();
    }
}
