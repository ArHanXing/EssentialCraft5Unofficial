package com.flameforge.essentialcraft5.block;

import com.flameforge.essentialcraft5.api.IColdBlock;
import net.minecraft.core.BlockPos;
import net.minecraft.world.level.BlockGetter;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.state.BlockState;

// 原作整块不透明但不挡光：注册时 noOcclusion 之外还得让天空光直接穿过，否则仍挡 1 级光（同 MachineBlock 的 transmitsSkylight）。
// AO 照原作（isFullCube 为 true），相邻方块的环境光遮蔽照常。
public class ColdStoneBlock extends Block implements IColdBlock {

    /** 原作 getColdModifier 的返回值 */
    public static final float COLD_MODIFIER = 0.5F;

    public ColdStoneBlock(Properties properties) {
        super(properties);
    }

    @Override
    public float getColdModifier(BlockGetter level, BlockPos pos, BlockState state) {
        return COLD_MODIFIER;
    }

    @Override
    public boolean propagatesSkylightDown(BlockState state, BlockGetter level, BlockPos pos) {
        return true;
    }
}
