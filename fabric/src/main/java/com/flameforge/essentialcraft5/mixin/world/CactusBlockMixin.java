package com.flameforge.essentialcraft5.mixin.world;

import com.flameforge.essentialcraft5.shim.common.util.TriState;
import com.flameforge.essentialcraft5.shim.core.ShimLoading;
import com.flameforge.essentialcraft5.shim.event.level.block.CropGrowEvent;
import com.llamalad7.mixinextras.sugar.Local;
import com.llamalad7.mixinextras.sugar.Share;
import com.llamalad7.mixinextras.sugar.ref.LocalBooleanRef;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.util.RandomSource;
import net.minecraft.world.level.LevelReader;
import net.minecraft.world.level.block.CactusBlock;
import net.minecraft.world.level.block.state.BlockState;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

@Mixin(CactusBlock.class)
abstract class CactusBlockMixin {
    @Inject(method = "canSurvive", at = @At(value = "INVOKE",
            target = "Lnet/minecraft/world/level/block/state/BlockState;is(Lnet/minecraft/world/level/block/Block;)Z"),
            cancellable = true, require = 1)
    private void essentialcraft5$soil(BlockState state, LevelReader level, BlockPos pos, CallbackInfoReturnable<Boolean> cir,
                                     @Local(index = 4) BlockState soil) {
        TriState decision = soil.canSustainPlant(level, pos.below(), Direction.UP, state);
        if (!decision.isDefault()) {
            cir.setReturnValue(decision.isTrue());
        }
    }

    @Inject(method = "randomTick", at = @At(value = "FIELD",
            target = "Lnet/minecraft/world/level/block/CactusBlock;AGE:Lnet/minecraft/world/level/block/state/properties/IntegerProperty;",
            ordinal = 0), cancellable = true, require = 1)
    private void essentialcraft5$pre(BlockState state, ServerLevel level, BlockPos pos, RandomSource random,
                                    CallbackInfo ci, @Share("growing") LocalBooleanRef growing) {
        var event = new CropGrowEvent.Pre(level, pos.above(), state);
        ShimLoading.GAME_BUS.post(event);
        if (event.getResult() == CropGrowEvent.Pre.Result.DO_NOT_GROW) {
            ci.cancel();
        } else {
            growing.set(true);
        }
    }

    @Inject(method = "randomTick", at = @At("TAIL"), require = 1)
    private void essentialcraft5$post(BlockState state, ServerLevel level, BlockPos pos, RandomSource random,
                                     CallbackInfo ci, @Share("growing") LocalBooleanRef growing) {
        if (growing.get()) {
            ShimLoading.GAME_BUS.post(new CropGrowEvent.Post(level, pos, state, level.getBlockState(pos)));
        }
    }
}
