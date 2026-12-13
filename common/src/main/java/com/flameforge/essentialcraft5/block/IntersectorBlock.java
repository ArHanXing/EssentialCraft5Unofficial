package com.flameforge.essentialcraft5.block;

import com.flameforge.essentialcraft5.blockentity.IntersectorBlockEntity;
import com.flameforge.essentialcraft5.registry.ECEnrichment;
import net.minecraft.world.level.block.entity.BlockEntityType;

// 原作 registerBlockSimple(…, 1, 1, 15) 不透光度 15，不透天空光
public class IntersectorBlock extends MachineBlock<IntersectorBlockEntity> {

    public IntersectorBlock(Properties properties) {
        super(properties, false);
    }

    @Override
    protected BlockEntityType<IntersectorBlockEntity> blockEntityType() {
        return ECEnrichment.INTERSECTOR_BE.get();
    }
}
