package com.flameforge.essentialcraft5.worldgen.hoanna.feature;

import com.flameforge.essentialcraft5.registry.ECMaterials;
import com.mojang.serialization.Codec;
import net.minecraft.core.BlockPos;
import net.minecraft.tags.BlockTags;
import net.minecraft.world.level.ChunkPos;
import net.minecraft.world.level.WorldGenLevel;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.levelgen.Heightmap;
import net.minecraft.world.level.levelgen.feature.Feature;
import net.minecraft.world.level.levelgen.feature.FeaturePlaceContext;
import net.minecraft.world.level.levelgen.feature.configurations.NoneFeatureConfiguration;
import net.minecraft.world.level.levelgen.structure.BoundingBox;

// cell_spread 24 / 12，和中景观不是一套格子；MOTION_BLOCKING 把水面算进去，所以要查脚下不是水。
// 有 blocks_midscape 结构引用的区块、中景观挑中的区块都不放。
public class MilestoneFeature extends Feature<NoneFeatureConfiguration> {

    public static final int HEIGHT = 4;

    public MilestoneFeature(Codec<NoneFeatureConfiguration> codec) {
        super(codec);
    }

    @Override
    public boolean place(FeaturePlaceContext<NoneFeatureConfiguration> context) {
        WorldGenLevel level = context.level();
        BlockPos origin = context.origin();
        ChunkPos chunk = new ChunkPos(origin);
        if (HoannaMidscape.isMidscapeChunk(level.getSeed(), chunk.x, chunk.z) || HoannaMidscape.blockedByStructures(level, chunk, 0)) {
            return false;
        }
        return placeAt(level, origin);
    }

    public static boolean placeAt(WorldGenLevel level, BlockPos foot) {
        if (!canPlaceAt(level, foot)) {
            return false;
        }
        BoundingBox box = FeatureSupport.writableBox(level, foot);
        BlockState stone = ECMaterials.FORTIFIED_STONE.get().defaultBlockState();
        for (int dy = 0; dy < HEIGHT - 1; dy++) {
            FeatureSupport.set(level, box, foot.above(dy), stone);
        }
        FeatureSupport.set(level, box, foot.above(HEIGHT - 1), HoannaFeatureBlocks.ruinMilestone());
        return true;
    }

    public static boolean canPlaceAt(WorldGenLevel level, BlockPos foot) {
        BlockState below = level.getBlockState(foot.below());
        if (!FeatureSupport.isGround(below) || below.is(BlockTags.LOGS) || below.is(BlockTags.LEAVES)) {
            return false;
        }
        for (int dy = 0; dy < HEIGHT; dy++) {
            BlockState state = level.getBlockState(foot.above(dy));
            if (!FeatureSupport.isClearable(state)) {
                return false;
            }
        }
        // 头顶露天：这一列挡路的最高一格不高于柱脚下面那格
        return level.getHeight(Heightmap.Types.MOTION_BLOCKING, foot.getX(), foot.getZ()) <= foot.getY();
    }
}
