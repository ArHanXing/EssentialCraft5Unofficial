package com.flameforge.essentialcraft5.block;

import com.flameforge.essentialcraft5.blockentity.ColdDistillatorBlockEntity;
import com.flameforge.essentialcraft5.registry.ECGenerators;
import net.minecraft.world.level.block.entity.BlockEntityType;

// 原作装了 CodeChickenLib 时改用 TESR 画同一个 OBJ，效果一样，这里只用方块模型
public class ColdDistillatorBlock extends MachineBlock<ColdDistillatorBlockEntity> {

    public ColdDistillatorBlock(Properties properties) {
        super(properties, true);
    }

    @Override
    protected BlockEntityType<ColdDistillatorBlockEntity> blockEntityType() {
        return ECGenerators.COLD_DISTILLATOR_BE.get();
    }
}
