package com.flameforge.essentialcraft5.block;

import com.flameforge.essentialcraft5.blockentity.MagicalFurnaceBlockEntity;
import com.flameforge.essentialcraft5.registry.ECVoidMachines;
import net.minecraft.core.BlockPos;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.entity.BlockEntityType;
import net.minecraft.world.level.block.state.BlockState;

// 只有正下方的虚空石变了才标脏，四角和产能器离得远，靠 20 刻复查
public class MagicalFurnaceBlock extends MachineBlock<MagicalFurnaceBlockEntity> {

    public MagicalFurnaceBlock(Properties properties) {
        // 原作 setLightOpacity(0)：天空光直接穿过
        super(properties, true);
    }

    @Override
    protected BlockEntityType<MagicalFurnaceBlockEntity> blockEntityType() {
        return ECVoidMachines.MAGICAL_FURNACE_BE.get();
    }

    @SuppressWarnings("deprecation")
    @Override
    public void neighborChanged(BlockState state, Level level, BlockPos pos, Block block, BlockPos fromPos, boolean moving) {
        super.neighborChanged(state, level, pos, block, fromPos, moving);
        if (!level.isClientSide && level.getBlockEntity(pos) instanceof MagicalFurnaceBlockEntity be) {
            be.structure().markDirty();
        }
    }
}
