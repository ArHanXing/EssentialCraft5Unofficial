package com.flameforge.essentialcraft5.block;

import com.flameforge.essentialcraft5.blockentity.AnimalSeparatorBlockEntity;
import com.flameforge.essentialcraft5.registry.ECSeparators;
import net.minecraft.world.level.block.entity.BlockEntityType;

// 红石只认上升沿；原作是有信号期间每次邻居更新都传一批
public class AnimalSeparatorBlock extends PulseMachineBlock<AnimalSeparatorBlockEntity> {

    private final boolean children;

    public AnimalSeparatorBlock(Properties properties, boolean children) {
        super(properties, false, true);
        this.children = children;
    }

    public boolean separatesChildren() {
        return children;
    }

    @Override
    protected BlockEntityType<AnimalSeparatorBlockEntity> blockEntityType() {
        return ECSeparators.ANIMAL_SEPARATOR_BE.get();
    }
}
