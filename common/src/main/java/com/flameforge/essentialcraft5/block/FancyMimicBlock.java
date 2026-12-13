package com.flameforge.essentialcraft5.block;

import com.flameforge.essentialcraft5.blockentity.FancyMimicBlockEntity;
import net.minecraft.core.BlockPos;
import net.minecraft.world.level.BlockGetter;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.shapes.CollisionContext;
import net.minecraft.world.phys.shapes.VoxelShape;
import org.jetbrains.annotations.Nullable;

// 有碰撞箱，碰撞 = 选框，同原作；直接用 MimicBlock#getShape，那边已经挡了伪装成拟态的存档、出错整格、带防重入。
// 伪装后的花纹由 init() 里 Camo.registerCamoBlock(方块, 花纹模型) 叠上去，原作是在 CUTOUT_MIPPED 层追加花纹。
// 不要加 dynamicShape()：加了以后状态不缓存碰撞形状，getShadeBrightness 这类区块渲染线程上的调用会经由碰撞形状去读方块实体。
// 缓存里的碰撞形状按没有方块实体算（整格），偏保守；实体移动走带上下文的版本，拿到的是真实形状。
public class FancyMimicBlock extends MimicBlock {

    private final FancyPattern pattern;

    public FancyMimicBlock(Properties properties, FancyPattern pattern) {
        super(properties);
        this.pattern = pattern;
    }

    public FancyPattern pattern() {
        return pattern;
    }

    @SuppressWarnings("deprecation")
    @Override
    public VoxelShape getCollisionShape(BlockState state, BlockGetter level, BlockPos pos, CollisionContext context) {
        return getShape(state, level, pos, context);
    }

    @Override
    public @Nullable BlockEntity newBlockEntity(BlockPos pos, BlockState state) {
        return new FancyMimicBlockEntity(pos, state);
    }
}
