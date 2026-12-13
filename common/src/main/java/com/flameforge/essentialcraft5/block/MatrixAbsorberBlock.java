package com.flameforge.essentialcraft5.block;

import com.flameforge.essentialcraft5.blockentity.MatrixAbsorberBlockEntity;
import com.flameforge.essentialcraft5.registry.ECBootstrap;
import net.minecraft.world.level.block.entity.BlockEntityType;

// 原作 registerBlockSimple(…, 1, 1, 0)：不透光度 0，所以 transmitsSkylight=true
public class MatrixAbsorberBlock extends MachineBlock<MatrixAbsorberBlockEntity> {

    public MatrixAbsorberBlock(Properties properties) {
        super(properties, true);
    }

    @Override
    protected BlockEntityType<MatrixAbsorberBlockEntity> blockEntityType() {
        return ECBootstrap.MATRIX_ABSORBER_BE.get();
    }
}
