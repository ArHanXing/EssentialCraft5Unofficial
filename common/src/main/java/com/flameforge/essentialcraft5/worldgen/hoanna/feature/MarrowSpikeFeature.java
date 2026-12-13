package com.flameforge.essentialcraft5.worldgen.hoanna.feature;

import com.mojang.serialization.Codec;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.util.RandomSource;
import net.minecraft.world.level.WorldGenLevel;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.levelgen.feature.Feature;
import net.minecraft.world.level.levelgen.feature.FeaturePlaceContext;
import net.minecraft.world.level.levelgen.feature.configurations.NoneFeatureConfiguration;
import net.minecraft.world.level.levelgen.structure.BoundingBox;

import java.util.ArrayList;
import java.util.List;

public class MarrowSpikeFeature extends Feature<NoneFeatureConfiguration> {

    public static final int MAX_HEIGHT = 9;
    public static final int GROUND_SEARCH = 6;

    public MarrowSpikeFeature(Codec<NoneFeatureConfiguration> codec) {
        super(codec);
    }

    @Override
    public boolean place(FeaturePlaceContext<NoneFeatureConfiguration> context) {
        WorldGenLevel level = context.level();
        BlockPos origin = context.origin();
        RandomSource random = context.random();
        BoundingBox box = FeatureSupport.writableBox(level, origin);
        int spikes = 3 + random.nextInt(4);
        List<BlockPos> cells = new ArrayList<>();
        boolean any = false;
        for (int i = 0; i < spikes; i++) {
            int x = origin.getX() + (i == 0 ? 0 : random.nextInt(7) - 3);
            int z = origin.getZ() + (i == 0 ? 0 : random.nextInt(7) - 3);
            int height = i == 0 ? 6 + random.nextInt(MAX_HEIGHT - 5) : 3 + random.nextInt(4);
            int ground = FeatureSupport.groundY(level, x, z, origin.getY() + 2, origin.getY() - GROUND_SEARCH, MarrowSpikeFeature::isSpikeBlock);
            if (ground == Integer.MIN_VALUE) {
                continue;
            }
            any |= placeSpike(level, box, new BlockPos(x, ground + 1, z), height, cells);
        }
        int marrow = Math.min(cells.size(), 2 + random.nextInt(4));
        for (int i = 0; i < marrow; i++) {
            FeatureSupport.set(level, box, cells.remove(random.nextInt(cells.size())), HoannaFeatureBlocks.frostMarrow());
        }
        return any;
    }

    public static boolean isSpikeBlock(BlockState state) {
        return state.is(Blocks.PACKED_ICE) || state.is(HoannaFeatureBlocks.frostMarrow().getBlock());
    }

    public static boolean placeSpike(WorldGenLevel level, BoundingBox box, BlockPos base, int height, List<BlockPos> marrowCells) {
        BlockState ice = Blocks.PACKED_ICE.defaultBlockState();
        boolean placed = false;
        BlockPos.MutableBlockPos pos = new BlockPos.MutableBlockPos();
        for (int dy = 0; dy < height; dy++) {
            pos.set(base.getX(), base.getY() + dy, base.getZ());
            BlockState current = level.getBlockState(pos);
            if (isSpikeBlock(current)) {
                // 已经立着（分块放时别的区块先放了这一截）：照样算放过，后面的加粗照常做
                placed = true;
                continue;
            }
            if (!FeatureSupport.isClearable(current)) {
                break;
            }
            if (FeatureSupport.set(level, box, pos.immutable(), ice)) {
                placed = true;
                if (marrowCells != null && dy < height - 1) {
                    marrowCells.add(pos.immutable());
                }
            }
        }
        if (height >= 6 && placed) {
            int thick = height / 3;
            for (Direction direction : Direction.Plane.HORIZONTAL) {
                for (int dy = 0; dy < thick; dy++) {
                    pos.set(base.getX() + direction.getStepX(), base.getY() + dy, base.getZ() + direction.getStepZ());
                    if (dy == 0 && !FeatureSupport.isGround(level.getBlockState(pos.below()))) {
                        break;
                    }
                    BlockState current = level.getBlockState(pos);
                    if (isSpikeBlock(current)) {
                        continue;
                    }
                    if (!FeatureSupport.isClearable(current)) {
                        break;
                    }
                    FeatureSupport.set(level, box, pos.immutable(), ice);
                }
            }
        }
        return placed;
    }
}
