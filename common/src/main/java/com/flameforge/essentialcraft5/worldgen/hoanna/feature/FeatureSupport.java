package com.flameforge.essentialcraft5.worldgen.hoanna.feature;

import com.flameforge.essentialcraft5.worldgen.hoanna.HoannaStructurePiece;
import net.minecraft.core.BlockPos;
import net.minecraft.tags.BlockTags;
import net.minecraft.world.level.ChunkPos;
import net.minecraft.world.level.LevelReader;
import net.minecraft.world.level.WorldGenLevel;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.levelgen.structure.BoundingBox;

import java.util.function.Predicate;

// WorldGenRegion 只能写起点区块 ± 1 的 3 × 3 区块，写到外面原版打错误、开发环境里还会停住；完整世界里也按这个框，和生成时一致。
// 找地面按方块找、不读高度图：生成中的区块和完整区块用的高度图种类不一样。
public final class FeatureSupport {

    public static final int FLAGS = Block.UPDATE_CLIENTS;

    private FeatureSupport() {
    }

    public static BoundingBox writableBox(WorldGenLevel level, BlockPos origin) {
        ChunkPos chunk = new ChunkPos(origin);
        return new BoundingBox(chunk.getMinBlockX() - 16, level.getMinBuildHeight(), chunk.getMinBlockZ() - 16,
                chunk.getMaxBlockX() + 16, level.getMaxBuildHeight() - 1, chunk.getMaxBlockZ() + 16);
    }

    public static boolean set(WorldGenLevel level, BoundingBox box, BlockPos pos, BlockState state) {
        if (!box.isInside(pos)) {
            return false;
        }
        boolean placed = level.setBlock(pos, state, FLAGS);
        if (placed && HoannaStructurePiece.needsShapeUpdate(state)) {
            HoannaStructurePiece.requestShapeUpdate(level, pos);
        }
        return placed;
    }

    @SuppressWarnings("deprecation")
    public static boolean isGround(BlockState state) {
        return !state.isAir() && state.getFluidState().isEmpty() && !state.canBeReplaced() && !state.is(BlockTags.LEAVES)
                && !state.is(Blocks.SNOW) && state.isSolid();
    }

    public static boolean isClearable(BlockState state) {
        return state.isAir() || (state.canBeReplaced() && state.getFluidState().isEmpty()) || state.is(Blocks.SNOW);
    }

    // 碰到液体就停：地物不放在水下，也不放在水面上
    public static int groundY(LevelReader level, int x, int z, int fromY, int minY) {
        return groundY(level, x, z, fromY, minY, state -> false);
    }

    public static int groundY(LevelReader level, int x, int z, int fromY, int minY, Predicate<BlockState> skip) {
        BlockPos.MutableBlockPos pos = new BlockPos.MutableBlockPos(x, fromY, z);
        for (int y = fromY; y >= minY; y--) {
            BlockState state = level.getBlockState(pos.setY(y));
            if (!state.getFluidState().isEmpty()) {
                return Integer.MIN_VALUE;
            }
            if (isGround(state) && !skip.test(state)) {
                return y;
            }
        }
        return Integer.MIN_VALUE;
    }

    public static int floorY(LevelReader level, int x, int z, int fromY, int minY) {
        BlockPos.MutableBlockPos pos = new BlockPos.MutableBlockPos(x, fromY, z);
        for (int y = fromY; y >= minY; y--) {
            if (isGround(level.getBlockState(pos.setY(y)))) {
                return y;
            }
        }
        return Integer.MIN_VALUE;
    }

    public static void clearAbove(WorldGenLevel level, BoundingBox box, BlockPos ground) {
        BlockPos above = ground.above();
        BlockState state = level.getBlockState(above);
        if (state.isAir() || !isClearable(state)) {
            return;
        }
        set(level, box, above, Blocks.AIR.defaultBlockState());
        BlockPos top = above.above();
        if (level.getBlockState(top).getBlock() == state.getBlock()) {
            set(level, box, top, Blocks.AIR.defaultBlockState());
        }
    }

    public static int intOf(long hash, int n) {
        return Math.min(n - 1, (int) (HoannaStructurePiece.unit(hash) * n));
    }
}
