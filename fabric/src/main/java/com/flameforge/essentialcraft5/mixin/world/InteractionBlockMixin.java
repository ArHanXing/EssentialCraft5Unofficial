package com.flameforge.essentialcraft5.mixin.world;

import com.flameforge.essentialcraft5.shim.common.extensions.IForgeBlock;
import com.flameforge.essentialcraft5.shim.core.world.InteractionFrame;
import com.flameforge.essentialcraft5.shim.event.level.BlockEvent;
import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.llamalad7.mixinextras.injector.wrapoperation.WrapOperation;
import net.minecraft.core.BlockPos;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.state.BlockState;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@Mixin(Block.class)
abstract class InteractionBlockMixin implements IForgeBlock {
    @Shadow protected abstract void popExperience(ServerLevel level, BlockPos pos, int amount);

    @WrapOperation(method = "dropResources(Lnet/minecraft/world/level/block/state/BlockState;Lnet/minecraft/world/level/Level;Lnet/minecraft/core/BlockPos;Lnet/minecraft/world/level/block/entity/BlockEntity;Lnet/minecraft/world/entity/Entity;Lnet/minecraft/world/item/ItemStack;)V",
            at = @At(value = "INVOKE",
                    target = "Lnet/minecraft/world/level/block/state/BlockState;spawnAfterBreak(Lnet/minecraft/server/level/ServerLevel;Lnet/minecraft/core/BlockPos;Lnet/minecraft/world/item/ItemStack;Z)V"), require = 1)
    private static void essentialcraft5$skipSecondRoll(BlockState state, ServerLevel level, BlockPos pos, ItemStack tool,
                                                      boolean dropXp, Operation<Void> original, BlockState originalState,
                                                      Level world, BlockPos originalPos, BlockEntity blockEntity, Entity breaker, ItemStack stack) {
        boolean vanillaXp = dropXp && InteractionFrame.mining(level, pos, state, breaker) == null;
        original.call(state, level, pos, tool, vanillaXp);
    }

    // 没有原版经验的矿石也可能被饰品加上一点。
    @Inject(method = "playerDestroy", at = @At("TAIL"), require = 1)
    private void essentialcraft5$experience(Level level, Player player, BlockPos pos, BlockState state,
                                           BlockEntity blockEntity, ItemStack stack, CallbackInfo ci) {
        BlockEvent.BreakEvent event = InteractionFrame.mining(level, pos, state, player);
        if (event != null && event.getExpToDrop() > 0 && level instanceof ServerLevel server) {
            popExperience(server, pos, event.getExpToDrop());
        }
    }
}
