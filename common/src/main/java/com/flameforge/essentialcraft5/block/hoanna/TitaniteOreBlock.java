package com.flameforge.essentialcraft5.block.hoanna;

import com.flameforge.essentialcraft5.client.HoannaResourcesClient;
import net.minecraft.core.BlockPos;
import net.minecraft.util.RandomSource;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.state.BlockState;

public class TitaniteOreBlock extends Block {

    public static final float TWINKLING_CHANCE_WINDOW = 0.40F;
    public static final float TWINKLING_CHANCE = 0.08F;

    public TitaniteOreBlock(Properties properties) {
        super(properties);
    }

    @Override
    public void animateTick(BlockState state, Level level, BlockPos pos, RandomSource random) {
        HoannaResourcesClient.titaniteGlint(level, pos, random);
    }
}
