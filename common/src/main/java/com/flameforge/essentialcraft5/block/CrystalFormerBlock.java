package com.flameforge.essentialcraft5.block;

import com.flameforge.essentialcraft5.blockentity.CrystalFormerBlockEntity;
import com.flameforge.essentialcraft5.registry.ECCrystal;
import net.minecraft.world.level.block.entity.BlockEntityType;

// 原作不透光度 0，所以透天空光
public class CrystalFormerBlock extends MachineBlock<CrystalFormerBlockEntity> {

    public CrystalFormerBlock(Properties properties) {
        super(properties, true);
    }

    @Override
    protected BlockEntityType<CrystalFormerBlockEntity> blockEntityType() {
        return ECCrystal.CRYSTAL_FORMER_BE.get();
    }
}
