package com.flameforge.essentialcraft5.mixin.world;

import java.util.ArrayList;
import java.util.List;
import java.util.function.Consumer;

import com.flameforge.essentialcraft5.shim.common.extensions.IBlockExtension;
import com.flameforge.essentialcraft5.shim.core.ShimLoading;
import com.flameforge.essentialcraft5.shim.event.level.BlockDropsEvent;
import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.llamalad7.mixinextras.injector.wrapoperation.WrapOperation;
import com.llamalad7.mixinextras.sugar.Local;
import com.llamalad7.mixinextras.sugar.Share;
import com.llamalad7.mixinextras.sugar.ref.LocalRef;
import net.minecraft.core.BlockPos;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.item.ItemEntity;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.state.BlockState;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;

@Mixin(Block.class)
abstract class InteractionBlockMixin implements IBlockExtension {
    @Unique private static final ThreadLocal<List<ItemEntity>> essentialcraft5$drops = new ThreadLocal<>();

    @Shadow protected abstract void popExperience(ServerLevel level, BlockPos pos, int amount);

    // 先让原版按掉落规则生成实体，等事件通过再放进世界。
    @WrapOperation(method = "popResource(Lnet/minecraft/world/level/Level;Ljava/util/function/Supplier;Lnet/minecraft/world/item/ItemStack;)V",
            at = @At(value = "INVOKE", target = "Lnet/minecraft/world/level/Level;addFreshEntity(Lnet/minecraft/world/entity/Entity;)Z"), require = 1)
    private static boolean essentialcraft5$capture(Level level, Entity entity, Operation<Boolean> original) {
        var drops = essentialcraft5$drops.get();
        if (drops != null && entity instanceof ItemEntity item) {
            drops.add(item);
            return true;
        }
        return original.call(level, entity);
    }

    @Unique
    private static List<ItemEntity> essentialcraft5$collect(List<ItemStack> stacks, Consumer<ItemStack> spawn, Operation<Void> original) {
        var previous = essentialcraft5$drops.get();
        var drops = new ArrayList<ItemEntity>(stacks.size());
        essentialcraft5$drops.set(drops);
        try {
            original.call(stacks, spawn);
            return drops;
        } finally {
            if (previous == null) {
                essentialcraft5$drops.remove();
            } else {
                essentialcraft5$drops.set(previous);
            }
        }
    }

    @Unique
    private static void essentialcraft5$finish(BlockState state, ServerLevel level, BlockPos pos, ItemStack tool,
                                             BlockEntity blockEntity, Entity breaker, List<ItemEntity> drops,
                                             boolean dropXp, Operation<Void> original) {
        var event = new BlockDropsEvent(level, pos, state, blockEntity, drops, breaker, tool);
        if (ShimLoading.GAME_BUS.post(event).isCanceled()) {
            return;
        }
        for (ItemEntity item : event.getDrops()) {
            level.addFreshEntity(item);
        }
        // 事件已经结算附魔与饰品，保留方块的其他采收行为。
        original.call(state, level, pos, tool, false);
        if (dropXp && event.getDroppedExperience() > 0) {
            ((InteractionBlockMixin) (Object) state.getBlock()).popExperience(level, pos, event.getDroppedExperience());
        }
    }

    @WrapOperation(method = "dropResources(Lnet/minecraft/world/level/block/state/BlockState;Lnet/minecraft/world/level/Level;Lnet/minecraft/core/BlockPos;)V",
            at = @At(value = "INVOKE", target = "Ljava/util/List;forEach(Ljava/util/function/Consumer;)V"), require = 1)
    private static void essentialcraft5$collectBlock(List<ItemStack> stacks, Consumer<ItemStack> spawn, Operation<Void> original,
                                                @Share("drops") LocalRef<List<ItemEntity>> drops) {
        drops.set(essentialcraft5$collect(stacks, spawn, original));
    }

    @WrapOperation(method = "dropResources(Lnet/minecraft/world/level/block/state/BlockState;Lnet/minecraft/world/level/Level;Lnet/minecraft/core/BlockPos;)V",
            at = @At(value = "INVOKE", target = "Lnet/minecraft/world/level/block/state/BlockState;spawnAfterBreak(Lnet/minecraft/server/level/ServerLevel;Lnet/minecraft/core/BlockPos;Lnet/minecraft/world/item/ItemStack;Z)V"), require = 1)
    private static void essentialcraft5$finishBlock(BlockState state, ServerLevel level, BlockPos pos, ItemStack tool,
                                               boolean dropXp, Operation<Void> original,
                                               @Share("drops") LocalRef<List<ItemEntity>> drops) {
        essentialcraft5$finish(state, level, pos, tool, null, null, drops.get(), dropXp, original);
    }

    @WrapOperation(method = "dropResources(Lnet/minecraft/world/level/block/state/BlockState;Lnet/minecraft/world/level/LevelAccessor;Lnet/minecraft/core/BlockPos;Lnet/minecraft/world/level/block/entity/BlockEntity;)V",
            at = @At(value = "INVOKE", target = "Ljava/util/List;forEach(Ljava/util/function/Consumer;)V"), require = 1)
    private static void essentialcraft5$collectContainer(List<ItemStack> stacks, Consumer<ItemStack> spawn, Operation<Void> original,
                                                @Share("drops") LocalRef<List<ItemEntity>> drops) {
        drops.set(essentialcraft5$collect(stacks, spawn, original));
    }

    @WrapOperation(method = "dropResources(Lnet/minecraft/world/level/block/state/BlockState;Lnet/minecraft/world/level/LevelAccessor;Lnet/minecraft/core/BlockPos;Lnet/minecraft/world/level/block/entity/BlockEntity;)V",
            at = @At(value = "INVOKE", target = "Lnet/minecraft/world/level/block/state/BlockState;spawnAfterBreak(Lnet/minecraft/server/level/ServerLevel;Lnet/minecraft/core/BlockPos;Lnet/minecraft/world/item/ItemStack;Z)V"), require = 1)
    private static void essentialcraft5$finishContainer(BlockState state, ServerLevel level, BlockPos pos, ItemStack tool,
                                               boolean dropXp, Operation<Void> original,
                                                 @Local(argsOnly = true) BlockEntity blockEntity,
                                               @Share("drops") LocalRef<List<ItemEntity>> drops) {
        essentialcraft5$finish(state, level, pos, tool, blockEntity, null, drops.get(), dropXp, original);
    }

    @WrapOperation(method = "dropResources(Lnet/minecraft/world/level/block/state/BlockState;Lnet/minecraft/world/level/Level;Lnet/minecraft/core/BlockPos;Lnet/minecraft/world/level/block/entity/BlockEntity;Lnet/minecraft/world/entity/Entity;Lnet/minecraft/world/item/ItemStack;)V",
            at = @At(value = "INVOKE", target = "Ljava/util/List;forEach(Ljava/util/function/Consumer;)V"), require = 1)
    private static void essentialcraft5$collectPlayer(List<ItemStack> stacks, Consumer<ItemStack> spawn, Operation<Void> original,
                                                @Share("drops") LocalRef<List<ItemEntity>> drops) {
        drops.set(essentialcraft5$collect(stacks, spawn, original));
    }

    @WrapOperation(method = "dropResources(Lnet/minecraft/world/level/block/state/BlockState;Lnet/minecraft/world/level/Level;Lnet/minecraft/core/BlockPos;Lnet/minecraft/world/level/block/entity/BlockEntity;Lnet/minecraft/world/entity/Entity;Lnet/minecraft/world/item/ItemStack;)V",
            at = @At(value = "INVOKE", target = "Lnet/minecraft/world/level/block/state/BlockState;spawnAfterBreak(Lnet/minecraft/server/level/ServerLevel;Lnet/minecraft/core/BlockPos;Lnet/minecraft/world/item/ItemStack;Z)V"), require = 1)
    private static void essentialcraft5$finishPlayer(BlockState state, ServerLevel level, BlockPos pos, ItemStack tool,
                                               boolean dropXp, Operation<Void> original,
                                                 @Local(argsOnly = true) BlockEntity blockEntity,
                                                 @Local(argsOnly = true) Entity breaker,
                                               @Share("drops") LocalRef<List<ItemEntity>> drops) {
        essentialcraft5$finish(state, level, pos, tool, blockEntity, breaker, drops.get(), dropXp, original);
    }
}
