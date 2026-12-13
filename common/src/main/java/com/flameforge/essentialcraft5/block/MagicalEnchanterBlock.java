package com.flameforge.essentialcraft5.block;

import com.flameforge.essentialcraft5.blockentity.MagicalEnchanterBlockEntity;
import com.flameforge.essentialcraft5.registry.ECDevices;
import net.minecraft.world.level.block.entity.BlockEntityType;

public class MagicalEnchanterBlock extends MachineBlock<MagicalEnchanterBlockEntity> {

    public MagicalEnchanterBlock(Properties properties) {
        super(properties, true);
    }

    @Override
    protected BlockEntityType<MagicalEnchanterBlockEntity> blockEntityType() {
        return ECDevices.MAGICAL_ENCHANTER_BE.get();
    }
}
