package com.flameforge.essentialcraft5.block;

import com.flameforge.essentialcraft5.blockentity.EnderGeneratorBlockEntity;
import com.flameforge.essentialcraft5.registry.ECSolar;
import net.minecraft.world.level.block.entity.BlockEntityType;

// 原作装了 CodeChickenLib 时改由 TESR 画同一个 OBJ，效果一样，这里只用方块模型
public class EnderGeneratorBlock extends MachineBlock<EnderGeneratorBlockEntity> {

    public EnderGeneratorBlock(Properties properties) {
        super(properties, true);
    }

    @Override
    protected BlockEntityType<EnderGeneratorBlockEntity> blockEntityType() {
        return ECSolar.ENDER_GENERATOR_BE.get();
    }
}
