package com.flameforge.essentialcraft5.block;

import com.flameforge.essentialcraft5.blockentity.CreativeESPEStorageBlockEntity;
import com.flameforge.essentialcraft5.registry.ECMithriline;
import net.minecraft.world.level.block.entity.BlockEntityType;

public class CreativeESPEStorageBlock extends MachineBlock<CreativeESPEStorageBlockEntity> {

    public CreativeESPEStorageBlock(Properties properties) {
        super(properties, false);
    }

    @Override
    protected BlockEntityType<CreativeESPEStorageBlockEntity> blockEntityType() {
        return ECMithriline.CREATIVE_ESPE_STORAGE_BE.get();
    }

    @Override
    protected boolean opensMenu() {
        return false;
    }
}
