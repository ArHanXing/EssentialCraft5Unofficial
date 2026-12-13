package com.flameforge.essentialcraft5.mixin.world;

import com.flameforge.essentialcraft5.shim.core.ShimLoading;
import com.flameforge.essentialcraft5.shim.event.entity.player.PlayerInteractEvent.LeftClickBlock;
import com.flameforge.essentialcraft5.shim.eventbus.api.Event.Result;
import com.flameforge.essentialcraft5.shim.core.world.InteractionFrame;
import com.llamalad7.mixinextras.injector.ModifyExpressionValue;
import com.llamalad7.mixinextras.injector.v2.WrapWithCondition;
import com.llamalad7.mixinextras.injector.wrapmethod.WrapMethod;
import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.llamalad7.mixinextras.injector.wrapoperation.WrapOperation;
import net.minecraft.client.Minecraft;
import net.minecraft.client.multiplayer.MultiPlayerGameMode;
import net.minecraft.client.player.LocalPlayer;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.BlockHitResult;
import org.spongepowered.asm.mixin.Final;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

@Mixin(MultiPlayerGameMode.class)
abstract class ClientGameModeMixin {
    @Shadow @Final private Minecraft minecraft;

    @WrapMethod(method = "startDestroyBlock", require = 1)
    private boolean essentialcraft5$leftClick(BlockPos pos, Direction face, Operation<Boolean> original) {
        try (var frame = new InteractionFrame(minecraft.player, pos)) {
            return original.call(pos, face);
        }
    }

    // 原版的开始挖掘预测回调没有独立的官方方法名。
    @WrapWithCondition(method = "method_41930", at = @At(value = "INVOKE",
            target = "Lnet/minecraft/world/level/block/state/BlockState;attack(Lnet/minecraft/world/level/Level;Lnet/minecraft/core/BlockPos;Lnet/minecraft/world/entity/player/Player;)V"), require = 1)
    private boolean essentialcraft5$attackBlock(BlockState state, Level level, BlockPos pos, Player player) {
        return InteractionFrame.useBlock();
    }

    @Inject(method = "continueDestroyBlock", at = @At(value = "INVOKE",
            target = "Lnet/minecraft/client/tutorial/Tutorial;onDestroyBlock(Lnet/minecraft/client/multiplayer/ClientLevel;Lnet/minecraft/core/BlockPos;Lnet/minecraft/world/level/block/state/BlockState;F)V",
            ordinal = 1, shift = At.Shift.AFTER), cancellable = true, require = 1)
    private void essentialcraft5$hold(BlockPos pos, Direction face, CallbackInfoReturnable<Boolean> cir) {
        var event = new LeftClickBlock(minecraft.player, pos, face, LeftClickBlock.Action.CLIENT_HOLD);
        if (ShimLoading.GAME_BUS.post(event) || event.getUseItem() == Result.DENY) {
            cir.setReturnValue(true);
        }
    }

    @WrapMethod(method = "useItemOn", require = 1)
    private InteractionResult essentialcraft5$rightClick(LocalPlayer player, InteractionHand hand, BlockHitResult hit,
                                                        Operation<InteractionResult> original) {
        try (var frame = new InteractionFrame(player, hit.getBlockPos())) {
            return original.call(player, hand, hit);
        }
    }

    @ModifyExpressionValue(method = "performUseItemOn", at = @At(value = "INVOKE",
            target = "Lnet/minecraft/client/player/LocalPlayer;isSecondaryUseActive()Z"), require = 1)
    private boolean essentialcraft5$secondaryUse(boolean original) {
        return InteractionFrame.secondaryUse(original);
    }

    @WrapOperation(method = "performUseItemOn", at = @At(value = "INVOKE",
            target = "Lnet/minecraft/world/level/block/state/BlockState;use(Lnet/minecraft/world/level/Level;Lnet/minecraft/world/entity/player/Player;Lnet/minecraft/world/InteractionHand;Lnet/minecraft/world/phys/BlockHitResult;)Lnet/minecraft/world/InteractionResult;"), require = 1)
    private InteractionResult essentialcraft5$useBlock(BlockState state, Level level, Player player,
                                                       InteractionHand hand, BlockHitResult hit, Operation<InteractionResult> original) {
        return InteractionFrame.useBlock() ? original.call(state, level, player, hand, hit) : InteractionResult.PASS;
    }

    // 前两次 isEmpty 判定潜行，第三次才决定手上的物品能否使用。
    @ModifyExpressionValue(method = "performUseItemOn", at = @At(value = "INVOKE",
            target = "Lnet/minecraft/world/item/ItemStack;isEmpty()Z", ordinal = 2), require = 1)
    private boolean essentialcraft5$empty(boolean original) {
        return InteractionFrame.skipItem(original);
    }

    @ModifyExpressionValue(method = "performUseItemOn", at = @At(value = "INVOKE",
            target = "Lnet/minecraft/world/item/ItemCooldowns;isOnCooldown(Lnet/minecraft/world/item/Item;)Z"), require = 1)
    private boolean essentialcraft5$onCooldown(boolean original) {
        return InteractionFrame.skipItem(original);
    }
}
