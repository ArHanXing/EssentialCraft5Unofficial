package com.flameforge.essentialcraft5.block;

import com.flameforge.essentialcraft5.blockentity.MagmaticSmelteryBlockEntity;
import com.flameforge.essentialcraft5.registry.ECMagmatic;
import net.minecraft.world.level.block.entity.BlockEntityType;

// 原作不透光度 0，所以透天空光
public class MagmaticSmelteryBlock extends MachineBlock<MagmaticSmelteryBlockEntity> {

    public MagmaticSmelteryBlock(Properties properties) {
        super(properties, true);
    }

    @Override
    protected BlockEntityType<MagmaticSmelteryBlockEntity> blockEntityType() {
        return ECMagmatic.MAGMATIC_SMELTERY_BE.get();
    }
}
