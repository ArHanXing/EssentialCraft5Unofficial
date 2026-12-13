package com.flameforge.essentialcraft5.worldgen.hoanna.feature;

import com.flameforge.essentialcraft5.registry.ECHoannaNature;
import com.mojang.serialization.Codec;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.tags.BlockTags;
import net.minecraft.util.RandomSource;
import net.minecraft.world.level.WorldGenLevel;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.RotatedPillarBlock;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.levelgen.feature.Feature;
import net.minecraft.world.level.levelgen.feature.FeaturePlaceContext;
import net.minecraft.world.level.levelgen.feature.configurations.NoneFeatureConfiguration;
import net.minecraft.world.level.levelgen.structure.BoundingBox;

// 恐惧之地、混沌腐化之地没有树，顺带给这两个群系补个木头来源
public class DeadTreeFeature extends Feature<NoneFeatureConfiguration> {

    public static final int MIN_HEIGHT = 3;
    public static final int MAX_HEIGHT = 6;
    public static final int GROUND_SEARCH = 6;

    public DeadTreeFeature(Codec<NoneFeatureConfiguration> codec) {
        super(codec);
    }

    @Override
    public boolean place(FeaturePlaceContext<NoneFeatureConfiguration> context) {
        WorldGenLevel level = context.level();
        BlockPos origin = context.origin();
        RandomSource random = context.random();
        BoundingBox box = FeatureSupport.writableBox(level, origin);
        int ground = FeatureSupport.groundY(level, origin.getX(), origin.getZ(), origin.getY(), origin.getY() - GROUND_SEARCH);
        if (ground == Integer.MIN_VALUE) {
            return false;
        }
        BlockPos base = new BlockPos(origin.getX(), ground, origin.getZ());
        BlockState soil = level.getBlockState(base);
        if (!soil.is(BlockTags.DIRT) && !soil.is(ECHoannaNature.DREAD_DIRT.get())) {
            return false;
        }
        int height = MIN_HEIGHT + random.nextInt(MAX_HEIGHT - MIN_HEIGHT + 1);
        int stripped = random.nextFloat() < 0.3F ? 1 + random.nextInt(2) : 0;
        int trunk = 0;
        for (int dy = 1; dy <= height; dy++) {
            BlockPos pos = base.above(dy);
            if (!FeatureSupport.isClearable(level.getBlockState(pos))) {
                break;
            }
            BlockState log = (dy > height - stripped ? Blocks.STRIPPED_DARK_OAK_LOG : Blocks.DARK_OAK_LOG).defaultBlockState();
            FeatureSupport.set(level, box, pos, log);
            trunk = dy;
        }
        if (trunk == 0) {
            return false;
        }
        int branches = trunk >= 4 ? random.nextInt(3) : 0;
        for (int i = 0; i < branches; i++) {
            Direction direction = Direction.Plane.HORIZONTAL.getRandomDirection(random);
            int y = trunk / 2 + 1 + random.nextInt(Math.max(1, trunk - trunk / 2 - 1));
            int length = 1 + random.nextInt(2);
            BlockState branch = Blocks.DARK_OAK_LOG.defaultBlockState().setValue(RotatedPillarBlock.AXIS, direction.getAxis());
            for (int step = 1; step <= length; step++) {
                BlockPos pos = base.above(y).relative(direction, step);
                if (!FeatureSupport.isClearable(level.getBlockState(pos))) {
                    break;
                }
                FeatureSupport.set(level, box, pos, branch);
            }
        }
        return true;
    }
}
