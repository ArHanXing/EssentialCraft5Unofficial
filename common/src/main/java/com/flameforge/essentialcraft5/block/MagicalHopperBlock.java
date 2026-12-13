package com.flameforge.essentialcraft5.block;

import com.flameforge.essentialcraft5.blockentity.MagicalHopperBlockEntity;
import com.flameforge.essentialcraft5.registry.ECLogistics;
import net.minecraft.core.Direction;
import net.minecraft.world.level.block.entity.BlockEntityType;

// /setblock 这类不经过放置上下文的默认朝下，同原作。
// 红石是有信号就停的电平开关，在方块实体的 tick 里看，不套上升沿。
public class MagicalHopperBlock extends FacingMachineBlock<MagicalHopperBlockEntity> {

    public MagicalHopperBlock(Properties properties) {
        super(properties, false, FacingRule.CLICKED_FACE, true);
        registerDefaultState(stateDefinition.any().setValue(FACING, Direction.DOWN));
    }

    @Override
    protected BlockEntityType<MagicalHopperBlockEntity> blockEntityType() {
        return ECLogistics.MAGICAL_HOPPER_BE.get();
    }
}
