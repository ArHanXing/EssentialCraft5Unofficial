package com.flameforge.essentialcraft5.block;

import com.flameforge.essentialcraft5.client.TeslaClient;
import net.minecraft.core.BlockPos;
import net.minecraft.util.RandomSource;
import net.minecraft.world.level.BlockGetter;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraftforge.api.distmarker.Dist;
import net.minecraftforge.fml.DistExecutor;

// 不要方块实体：原作的方块实体只在客户端每 tick 1% 概率往上找线圈冒火花，渲染盒还是无限大；这里改在 animateTick 里做。
// 1.20.1 客户端每 tick 在玩家周围抽 667 × 2 个位置做 animateTick，离玩家两三格的方块每 tick 约 10%~15%，
// 所以先按 SPARK_CHANCE 压一道，再按位置记 40 tick 冷却（原作电弧存活 40 tick、期间不再冒）。
// 射程原作每层 +1、无上限，这里 +2、封顶 32，见 MRUCoilBlockEntity。
public class MRUCoilHardenerBlock extends Block {

    public static final float SPARK_CHANCE = 0.1F;

    public MRUCoilHardenerBlock(Properties properties) {
        super(properties);
    }

    @Override
    public boolean propagatesSkylightDown(BlockState state, BlockGetter level, BlockPos pos) {
        return true;
    }

    @SuppressWarnings("deprecation")
    @Override
    public float getShadeBrightness(BlockState state, BlockGetter level, BlockPos pos) {
        return 1F;
    }

    @Override
    public void animateTick(BlockState state, Level level, BlockPos pos, RandomSource random) {
        if (random.nextFloat() < SPARK_CHANCE) {
            DistExecutor.unsafeRunWhenOn(Dist.CLIENT, () -> () -> TeslaClient.hardenerSpark(level, pos, random));
        }
    }
}
