package com.flameforge.essentialcraft5.block;

import com.flameforge.essentialcraft5.client.VoidClient;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.util.RandomSource;
import net.minecraft.world.level.BlockGetter;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraftforge.api.distmarker.Dist;
import net.minecraftforge.fml.DistExecutor;

// 原作开着随机刻但 updateTick 是空的，这里不开。
// 原作每次冒 48 个粒子，这里限量、按格冷却、离镜头远的不冒；原作的 mruFX 只有戴单片镜才看得见，这里用原版粉尘画 MRU 紫，谁都看得见（同聚集体）。
// 原作粒子往下落，城镇里悬浮器埋在墙角下，全钻进地里；这里改成从顶面往上一条竖线加腰上一圈，被挡住的面不冒，名额让给看得见的面。
// 原作不透光度 0：不遮挡、天空光往下透；碰撞照原作整格，上面能站人。
public class LevitatorBlock extends Block {

    // 原作每次 48 个
    public static final int MAX_PARTICLES = 12;
    public static final int MAX_CAMERA_DISTANCE = 24;
    public static final int COLUMN_PARTICLES = 8;
    // 原版红石粉 1；0.7 在几格外几乎看不见
    public static final float DUST_SCALE = 1.3F;
    // 按 Direction.get3DDataValue 排位，顶面 = 1 << 1
    public static final int FACE_UP = 1 << 1;
    public static final int FACE_SIDES = 0b111100;

    public LevitatorBlock(Properties properties) {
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
        DistExecutor.unsafeRunWhenOn(Dist.CLIENT, () -> () -> VoidClient.levitatorParticles(level, pos, random));
    }

    // 下面是纯逻辑，两端都能加载，GameTest 直接测

    public static int openFaces(BlockGetter level, BlockPos pos) {
        int mask = 0;
        BlockPos.MutableBlockPos cursor = new BlockPos.MutableBlockPos();
        for (Direction face : FACES) {
            cursor.setWithOffset(pos, face);
            if (!level.getBlockState(cursor).isSolidRender(level, cursor)) {
                mask |= faceBit(face);
            }
        }
        return mask;
    }

    public static int faceBit(Direction face) {
        return 1 << face.get3DDataValue();
    }

    public static int columnParticles(int openFaces) {
        if ((openFaces & FACE_UP) == 0) {
            return 0;
        }
        return (openFaces & FACE_SIDES) == 0 ? MAX_PARTICLES : COLUMN_PARTICLES;
    }

    public static int ringParticles(int openFaces) {
        if ((openFaces & FACE_SIDES) == 0) {
            return 0;
        }
        return MAX_PARTICLES - columnParticles(openFaces);
    }

    private static final Direction[] FACES = {Direction.UP, Direction.NORTH, Direction.SOUTH, Direction.WEST, Direction.EAST};
}
