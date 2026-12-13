package com.flameforge.essentialcraft5.block;

import com.flameforge.essentialcraft5.client.VoidClient;
import net.minecraft.core.BlockPos;
import net.minecraft.util.RandomSource;
import net.minecraft.world.level.BlockGetter;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.shapes.CollisionContext;
import net.minecraft.world.phys.shapes.VoxelShape;
import net.minecraftforge.api.distmarker.Dist;
import net.minecraftforge.fml.DistExecutor;

// 原作开着空转的随机刻，这里不开；原作每次冒 50 个粒子，这里限量、按格冷却、离镜头远的不冒。
// 原作的 mruFX 只有戴单片镜才看得见，这里用原版粉尘谁都看得见，放大到 DUST_SCALE 几格外也看得出 MRU 紫。
public class SpreaderBlock extends Block {

    // 原作 setLightLevel(1F) = 15
    public static final int LIGHT = 15;
    // 原作 50
    public static final int MAX_PARTICLES = 10;
    public static final float DUST_SCALE = 1.4F;
    private static final VoxelShape SHAPE = Block.box(4.8D, 0D, 4.8D, 11.2D, 12.8D, 11.2D);

    public SpreaderBlock(Properties properties) {
        super(properties);
    }

    @SuppressWarnings("deprecation")
    @Override
    public VoxelShape getShape(BlockState state, BlockGetter level, BlockPos pos, CollisionContext context) {
        return SHAPE;
    }

    @SuppressWarnings("deprecation")
    @Override
    public float getShadeBrightness(BlockState state, BlockGetter level, BlockPos pos) {
        return 1F;
    }

    @Override
    public void animateTick(BlockState state, Level level, BlockPos pos, RandomSource random) {
        DistExecutor.unsafeRunWhenOn(Dist.CLIENT, () -> () -> VoidClient.spreaderParticles(level, pos, random));
    }
}
