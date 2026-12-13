package com.flameforge.essentialcraft5.worldgen.hoanna.feature;

import com.flameforge.essentialcraft5.registry.ECHoannaNature;
import com.flameforge.essentialcraft5.worldgen.hoanna.HoannaStructurePiece;
import com.mojang.serialization.Codec;
import net.minecraft.core.BlockPos;
import net.minecraft.tags.BlockTags;
import net.minecraft.world.level.WorldGenLevel;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.levelgen.feature.Feature;
import net.minecraft.world.level.levelgen.feature.FeaturePlaceContext;
import net.minecraft.world.level.levelgen.feature.configurations.NoneFeatureConfiguration;
import net.minecraft.world.level.levelgen.structure.BoundingBox;

// 世界生成时 charge 2、半满，玩家第一次路过就能收一次。
// 高度图那一格可能是草丛顶上，往下 6 格内找地面；只换地表那一层的泥土、沙、石头，别人放的方块和矿石不换。
public class LeyVentFeature extends Feature<NoneFeatureConfiguration> {

    public static final int GENERATED_CHARGE = 2;
    public static final int GROUND_SEARCH = 6;
    private static final long SCORCH_SALT = 0x3C6EF372FE94F82BL;

    public LeyVentFeature(Codec<NoneFeatureConfiguration> codec) {
        super(codec);
    }

    @Override
    public boolean place(FeaturePlaceContext<NoneFeatureConfiguration> context) {
        WorldGenLevel level = context.level();
        BlockPos origin = context.origin();
        BoundingBox box = FeatureSupport.writableBox(level, origin);
        int ground = FeatureSupport.groundY(level, origin.getX(), origin.getZ(), origin.getY(), origin.getY() - GROUND_SEARCH);
        if (ground == Integer.MIN_VALUE) {
            return false;
        }
        return placeVent(level, box, new BlockPos(origin.getX(), ground, origin.getZ()), GENERATED_CHARGE, level.getSeed());
    }

    // ground 已经是喷口也照放：分块放时别的区块可能先放过了。
    // 焦土按格子坐标哈希选、不用顺序随机，跨区块分几次放结果一样，混沌裂隙靠这个。
    public static boolean placeVent(WorldGenLevel level, BoundingBox box, BlockPos ground, int charge, long seed) {
        BlockState current = level.getBlockState(ground);
        if (!isSurfaceSoil(current) && !current.is(HoannaFeatureBlocks.leyVent(charge).getBlock())) {
            return false;
        }
        if (box.isInside(ground)) {
            FeatureSupport.set(level, box, ground, HoannaFeatureBlocks.leyVent(charge));
            FeatureSupport.clearAbove(level, box, ground);
        }
        BlockPos.MutableBlockPos pos = new BlockPos.MutableBlockPos();
        for (int dx = -1; dx <= 1; dx++) {
            for (int dz = -1; dz <= 1; dz++) {
                if (dx == 0 && dz == 0) {
                    continue;
                }
                pos.set(ground.getX() + dx, ground.getY(), ground.getZ() + dz);
                if (!box.isInside(pos) || !isSurfaceSoil(level.getBlockState(pos)) || !FeatureSupport.isClearable(level.getBlockState(pos.above()))) {
                    continue;
                }
                boolean coarse = FeatureSupport.intOf(HoannaStructurePiece.posHash(pos.getX(), pos.getY(), pos.getZ(), seed ^ SCORCH_SALT), 3) < 2;
                BlockState scorched = coarse ? Blocks.COARSE_DIRT.defaultBlockState() : ECHoannaNature.DREAD_DIRT.get().defaultBlockState();
                FeatureSupport.set(level, box, pos.immutable(), scorched);
                FeatureSupport.clearAbove(level, box, pos.immutable());
            }
        }
        return true;
    }

    public static boolean isSurfaceSoil(BlockState state) {
        return state.is(BlockTags.DIRT) || state.is(BlockTags.SAND) || state.is(Blocks.GRAVEL) || state.is(Blocks.STONE)
                || state.is(Blocks.SNOW_BLOCK) || state.is(ECHoannaNature.DREAD_DIRT.get());
    }
}
