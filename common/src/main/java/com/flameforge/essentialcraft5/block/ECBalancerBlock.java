package com.flameforge.essentialcraft5.block;

import com.flameforge.essentialcraft5.enrichment.EnrichmentControllers;
import com.flameforge.essentialcraft5.enrichment.EnrichmentStabilizer;
import net.minecraft.core.BlockPos;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.state.BlockState;

// 原作方块实体每 tick 做一次 AABB 实体查询给聚集体续稳定期；这里不要方块实体，由控制器按自己的复查节奏统一做。
// 玩家放、挖由 EnrichmentControllers 的事件监听管，这里另管 /setblock、活塞这类不发事件的情况。
public class ECBalancerBlock extends Block implements EnrichmentStabilizer {

    public ECBalancerBlock(Properties properties) {
        super(properties);
    }

    @SuppressWarnings("deprecation")
    @Override
    public void onPlace(BlockState state, Level level, BlockPos pos, BlockState oldState, boolean movedByPiston) {
        super.onPlace(state, level, pos, oldState, movedByPiston);
        if (!level.isClientSide && !oldState.is(state.getBlock())) {
            EnrichmentControllers.notifyChanged(level, pos);
        }
    }

    @SuppressWarnings("deprecation")
    @Override
    public void onRemove(BlockState state, Level level, BlockPos pos, BlockState newState, boolean movedByPiston) {
        if (!level.isClientSide && !state.is(newState.getBlock())) {
            EnrichmentControllers.notifyChanged(level, pos);
        }
        super.onRemove(state, level, pos, newState, movedByPiston);
    }
}
