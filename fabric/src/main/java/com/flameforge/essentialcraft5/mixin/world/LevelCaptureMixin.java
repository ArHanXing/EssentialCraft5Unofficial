package com.flameforge.essentialcraft5.mixin.world;

import com.flameforge.essentialcraft5.shim.common.util.BlockCapture;
import com.flameforge.essentialcraft5.shim.common.util.BlockSnapshot;
import com.llamalad7.mixinextras.injector.ModifyReturnValue;
import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.llamalad7.mixinextras.injector.wrapoperation.WrapOperation;
import com.llamalad7.mixinextras.sugar.Local;
import com.llamalad7.mixinextras.sugar.Share;
import com.llamalad7.mixinextras.sugar.ref.LocalBooleanRef;
import net.minecraft.core.BlockPos;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.chunk.LevelChunk;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;

@Mixin(Level.class)
abstract class LevelCaptureMixin implements BlockCapture.Access {
    @Unique private final BlockCapture ec5$capture = new BlockCapture((Level) (Object) this);

    @Override
    public BlockCapture ec5$capture() {
        return ec5$capture;
    }

    @WrapOperation(method = "setBlock(Lnet/minecraft/core/BlockPos;Lnet/minecraft/world/level/block/state/BlockState;II)Z",
            at = @At(value = "INVOKE", target = "Lnet/minecraft/world/level/chunk/LevelChunk;setBlockState(Lnet/minecraft/core/BlockPos;Lnet/minecraft/world/level/block/state/BlockState;Z)Lnet/minecraft/world/level/block/state/BlockState;"),
            require = 1)
    private BlockState ec5$write(LevelChunk chunk, BlockPos pos, BlockState state, boolean moving,
                                 Operation<BlockState> original, @Local(argsOnly = true, ordinal = 0) int flags,
                                 @Share("captured") LocalBooleanRef captured) {
        BlockState replay = ec5$capture.consumeReplay(pos, state);
        if (replay != null) {
            return replay;
        }
        Level level = (Level) (Object) this;
        if (level.isClientSide || !ec5$capture.captureBlockSnapshots) {
            return original.call(chunk, pos, state, moving);
        }
        BlockSnapshot snapshot = BlockSnapshot.create(level.dimension(), level, pos, flags);
        ec5$capture.capturedBlockSnapshots.add(snapshot);
        try {
            if (original.call(chunk, pos, state, moving) == null) {
                ec5$capture.capturedBlockSnapshots.remove(snapshot);
            } else {
                captured.set(true);
            }
        } catch (RuntimeException | Error failure) {
            if (snapshot.getCurrentBlock() == snapshot.getReplacedBlock()) {
                ec5$capture.capturedBlockSnapshots.remove(snapshot);
            }
            throw failure;
        }
        // 暂不通知相邻方块，真正的返回值交给方法出口。
        return null;
    }

    @ModifyReturnValue(method = "setBlock(Lnet/minecraft/core/BlockPos;Lnet/minecraft/world/level/block/state/BlockState;II)Z",
            at = @At("RETURN"), require = 1)
    private boolean ec5$result(boolean result, @Share("captured") LocalBooleanRef captured) {
        return result || captured.get();
    }
}
