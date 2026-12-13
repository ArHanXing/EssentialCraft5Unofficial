package com.flameforge.essentialcraft5.block;

import com.flameforge.essentialcraft5.blockentity.CrafterBlockEntity;
import com.flameforge.essentialcraft5.registry.ECCrafter;
import net.minecraft.world.level.block.entity.BlockEntityType;

public class CrafterBlock extends PulseMachineBlock<CrafterBlockEntity> {

    public CrafterBlock(Properties properties) {
        super(properties, false, false);
    }

    @Override
    protected BlockEntityType<CrafterBlockEntity> blockEntityType() {
        return ECCrafter.CRAFTER_BE.get();
    }
}
