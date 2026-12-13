package com.flameforge.essentialcraft5.block;

import com.flameforge.essentialcraft5.blockentity.SunRayAbsorberBlockEntity;
import com.flameforge.essentialcraft5.registry.ECSolar;
import net.minecraft.world.level.block.entity.BlockEntityType;

public class SunRayAbsorberBlock extends MachineBlock<SunRayAbsorberBlockEntity> {

    public SunRayAbsorberBlock(Properties properties) {
        super(properties, true);
    }

    @Override
    protected BlockEntityType<SunRayAbsorberBlockEntity> blockEntityType() {
        return ECSolar.SUN_RAY_ABSORBER_BE.get();
    }
}
