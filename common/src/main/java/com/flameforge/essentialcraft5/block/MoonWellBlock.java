package com.flameforge.essentialcraft5.block;

import com.flameforge.essentialcraft5.blockentity.MoonWellBlockEntity;
import com.flameforge.essentialcraft5.registry.ECBlockEntities;
import net.minecraft.world.level.block.entity.BlockEntityType;

public class MoonWellBlock extends MachineBlock<MoonWellBlockEntity> {

    public MoonWellBlock(Properties properties) {
        super(properties, true);
    }

    @Override
    protected BlockEntityType<MoonWellBlockEntity> blockEntityType() {
        return ECBlockEntities.MOON_WELL.get();
    }
}
