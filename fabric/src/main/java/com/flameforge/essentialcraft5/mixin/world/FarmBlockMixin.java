package com.flameforge.essentialcraft5.mixin.world;

import com.flameforge.essentialcraft5.shim.core.ShimLoading;
import com.flameforge.essentialcraft5.shim.event.level.BlockEvent;
import net.minecraft.core.BlockPos;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.FarmBlock;
import net.minecraft.world.level.block.state.BlockState;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@Mixin(FarmBlock.class)
abstract class FarmBlockMixin extends Block {
    protected FarmBlockMixin(Properties properties) {
        super(properties);
    }

    @Inject(method = "fallOn", at = @At("HEAD"), cancellable = true, require = 1)
    private void essentialcraft5$trample(Level level, BlockState state, BlockPos pos, Entity entity, float distance, CallbackInfo ci) {
        if (level.isClientSide) {
            return;
        }
        // canTrample 包含原版那次概率判定，通过后不能再掷一次。
        BlockState dirt = Blocks.DIRT.defaultBlockState();
        if (entity.canTrample(dirt, pos, distance)
                && !ShimLoading.GAME_BUS.post(new BlockEvent.FarmlandTrampleEvent(level, pos, dirt, distance, entity)).isCanceled()) {
            FarmBlock.turnToDirt(entity, state, level, pos);
        }
        super.fallOn(level, state, pos, entity, distance);
        ci.cancel();
    }
}
