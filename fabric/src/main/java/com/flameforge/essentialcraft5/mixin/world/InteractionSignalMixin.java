package com.flameforge.essentialcraft5.mixin.world;

import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.llamalad7.mixinextras.injector.wrapoperation.WrapOperation;
import net.minecraft.core.BlockPos;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.state.BlockState;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@Mixin(Level.class)
abstract class InteractionSignalMixin {
    @WrapOperation(method = "updateNeighbourForOutputSignal", at = @At(value = "INVOKE",
            target = "Lnet/minecraft/world/level/Level;getBlockState(Lnet/minecraft/core/BlockPos;)Lnet/minecraft/world/level/block/state/BlockState;",
            ordinal = 0), require = 1)
    private BlockState essentialcraft5$horizontal(Level level, BlockPos pos, Operation<BlockState> original,
                                                 BlockPos changed, Block source) {
        BlockState state = original.call(level, pos);
        state.onNeighborChange(level, pos, changed);
        return state;
    }

    // 原版只遍历水平方向，转换器上下两面也能输出。
    @Inject(method = "updateNeighbourForOutputSignal", at = @At("HEAD"), require = 1)
    private void essentialcraft5$vertical(BlockPos changed, Block source, CallbackInfo ci) {
        Level level = (Level) (Object) this;
        if (level.hasChunkAt(changed)) {
            BlockPos above = changed.above();
            BlockPos below = changed.below();
            level.getBlockState(above).onNeighborChange(level, above, changed);
            level.getBlockState(below).onNeighborChange(level, below, changed);
        }
    }
}
