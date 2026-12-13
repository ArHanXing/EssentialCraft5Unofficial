package com.flameforge.essentialcraft5.block;

import com.flameforge.essentialcraft5.blockentity.CreativeMRUStorageBlockEntity;
import com.flameforge.essentialcraft5.registry.ECBlockEntities;
import net.minecraft.world.level.block.entity.BlockEntityType;

public class CreativeMRUStorageBlock extends MachineBlock<CreativeMRUStorageBlockEntity> {

    public CreativeMRUStorageBlock(Properties properties) {
        super(properties, false);
    }

    @Override
    protected BlockEntityType<CreativeMRUStorageBlockEntity> blockEntityType() {
        return ECBlockEntities.CREATIVE_MRU_STORAGE.get();
    }

    @Override
    protected boolean opensMenu() {
        return false;
    }
}
