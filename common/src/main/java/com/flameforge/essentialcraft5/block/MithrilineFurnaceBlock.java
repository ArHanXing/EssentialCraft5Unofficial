package com.flameforge.essentialcraft5.block;

import com.flameforge.essentialcraft5.blockentity.MithrilineFurnaceBlockEntity;
import com.flameforge.essentialcraft5.registry.ECMithriline;
import net.minecraft.world.level.block.entity.BlockEntityType;

// 不覆盖 onPlace / neighborChanged 标脏：新放下的方块实体第一次 tick 就会判定，结构里又没有一格紧挨着熔炉，靠每 20 tick 复查。
// 原作不透光度 1，所以不透天空光。
public class MithrilineFurnaceBlock extends MachineBlock<MithrilineFurnaceBlockEntity> {

    public MithrilineFurnaceBlock(Properties properties) {
        super(properties, false);
    }

    @Override
    protected BlockEntityType<MithrilineFurnaceBlockEntity> blockEntityType() {
        return ECMithriline.MITHRILINE_FURNACE_BE.get();
    }
}
