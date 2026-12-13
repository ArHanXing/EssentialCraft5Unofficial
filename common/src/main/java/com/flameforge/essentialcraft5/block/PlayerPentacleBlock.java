package com.flameforge.essentialcraft5.block;

import com.flameforge.essentialcraft5.blockentity.PlayerPentacleBlockEntity;
import com.flameforge.essentialcraft5.registry.ECPentacle;
import net.minecraft.core.BlockPos;
import net.minecraft.world.level.BlockGetter;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.entity.BlockEntityType;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.shapes.CollisionContext;
import net.minecraft.world.phys.shapes.VoxelShape;

// 原作 breakBlock 把方块实体强转成 IInventory 再掉物品，五芒星没有物品栏，一挖就抛 ClassCastException；这里方块实体没有物品栏，onRemove 什么都不掉
public class PlayerPentacleBlock extends MachineBlock<PlayerPentacleBlockEntity> {

    private static final VoxelShape SHAPE = Block.box(0D, 0D, 0D, 16D, 1D, 16D);

    public PlayerPentacleBlock(Properties properties) {
        super(properties, true);
    }

    @Override
    protected BlockEntityType<PlayerPentacleBlockEntity> blockEntityType() {
        return ECPentacle.PLAYER_PENTACLE_BE.get();
    }

    @SuppressWarnings("deprecation")
    @Override
    public VoxelShape getShape(BlockState state, BlockGetter level, BlockPos pos, CollisionContext context) {
        return SHAPE;
    }
}
