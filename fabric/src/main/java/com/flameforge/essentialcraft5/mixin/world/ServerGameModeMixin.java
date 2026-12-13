package com.flameforge.essentialcraft5.mixin.world;

import com.flameforge.essentialcraft5.shim.common.ForgeHooks;
import com.flameforge.essentialcraft5.shim.core.world.InteractionFrame;
import com.llamalad7.mixinextras.injector.ModifyExpressionValue;
import com.llamalad7.mixinextras.injector.v2.WrapWithCondition;
import com.llamalad7.mixinextras.injector.wrapmethod.WrapMethod;
import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.llamalad7.mixinextras.injector.wrapoperation.WrapOperation;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.network.protocol.game.ServerboundPlayerActionPacket;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.server.level.ServerPlayerGameMode;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.BlockHitResult;
import org.spongepowered.asm.mixin.Final;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;

@Mixin(ServerPlayerGameMode.class)
abstract class ServerGameModeMixin {
    @Shadow @Final protected ServerPlayer player;

    @WrapMethod(method = "destroyBlock", require = 1)
    private boolean essentialcraft5$mining(BlockPos pos, Operation<Boolean> original) {
        try (var frame = new InteractionFrame(player, pos)) {
            return original.call(pos);
        }
    }

    @WrapMethod(method = "handleBlockBreakAction", require = 1)
    private void essentialcraft5$leftClick(BlockPos pos, ServerboundPlayerActionPacket.Action action, Direction face,
                                          int height, int sequence, Operation<Void> original) {
        try (var frame = new InteractionFrame(player, pos)) {
            // START 由 Fabric 的 AttackBlockCallback 派发。
            if (action == ServerboundPlayerActionPacket.Action.STOP_DESTROY_BLOCK
                    || action == ServerboundPlayerActionPacket.Action.ABORT_DESTROY_BLOCK) {
                if (ForgeHooks.onLeftClickBlock(player, pos, face, action).isCanceled()) {
                    return;
                }
            }
            original.call(pos, action, face, height, sequence);
        }
    }

    @WrapWithCondition(method = "handleBlockBreakAction", at = @At(value = "INVOKE",
            target = "Lnet/minecraft/world/level/block/state/BlockState;attack(Lnet/minecraft/world/level/Level;Lnet/minecraft/core/BlockPos;Lnet/minecraft/world/entity/player/Player;)V"), require = 1)
    private boolean essentialcraft5$attackBlock(BlockState state, Level level, BlockPos pos, Player player) {
        return InteractionFrame.useBlock();
    }

    @WrapMethod(method = "useItemOn", require = 1)
    private InteractionResult essentialcraft5$rightClick(ServerPlayer player, Level level, ItemStack stack, InteractionHand hand,
                                                        BlockHitResult hit, Operation<InteractionResult> original) {
        try (var frame = new InteractionFrame(player, hit.getBlockPos())) {
            return original.call(player, level, stack, hand, hit);
        }
    }

    @ModifyExpressionValue(method = "useItemOn", at = @At(value = "INVOKE",
            target = "Lnet/minecraft/server/level/ServerPlayer;isSecondaryUseActive()Z"), require = 1)
    private boolean essentialcraft5$secondaryUse(boolean original) {
        return InteractionFrame.secondaryUse(original);
    }

    @WrapOperation(method = "useItemOn", at = @At(value = "INVOKE",
            target = "Lnet/minecraft/world/level/block/state/BlockState;use(Lnet/minecraft/world/level/Level;Lnet/minecraft/world/entity/player/Player;Lnet/minecraft/world/InteractionHand;Lnet/minecraft/world/phys/BlockHitResult;)Lnet/minecraft/world/InteractionResult;"), require = 1)
    private InteractionResult essentialcraft5$useBlock(BlockState state, Level level, Player player,
                                                       InteractionHand hand, BlockHitResult hit, Operation<InteractionResult> original) {
        return InteractionFrame.useBlock() ? original.call(state, level, player, hand, hit) : InteractionResult.PASS;
    }

    // 前两次 isEmpty 判定潜行，第三次才决定手上的物品能否使用。
    @ModifyExpressionValue(method = "useItemOn", at = @At(value = "INVOKE",
            target = "Lnet/minecraft/world/item/ItemStack;isEmpty()Z", ordinal = 2), require = 1)
    private boolean essentialcraft5$empty(boolean original) {
        return InteractionFrame.skipItem(original);
    }

    @ModifyExpressionValue(method = "useItemOn", at = @At(value = "INVOKE",
            target = "Lnet/minecraft/world/item/ItemCooldowns;isOnCooldown(Lnet/minecraft/world/item/Item;)Z"), require = 1)
    private boolean essentialcraft5$onCooldown(boolean original) {
        return InteractionFrame.skipItem(original);
    }
}
