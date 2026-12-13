package com.flameforge.essentialcraft5.shim.common;

import com.flameforge.essentialcraft5.shim.event.entity.EntityTravelToDimensionEvent;
import com.flameforge.essentialcraft5.shim.event.entity.living.LivingChangeTargetEvent;
import com.flameforge.essentialcraft5.shim.event.entity.living.LivingEvent;
import com.flameforge.essentialcraft5.shim.event.entity.living.LivingFallEvent;
import com.flameforge.essentialcraft5.shim.event.entity.player.PlayerInteractEvent;
import net.fabricmc.fabric.api.registry.FuelRegistry;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.network.protocol.game.ServerboundPlayerActionPacket;
import net.minecraft.resources.ResourceKey;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.item.ItemEntity;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.crafting.RecipeType;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.BlockHitResult;

import static com.flameforge.essentialcraft5.shim.core.ShimLoading.GAME_BUS;

public final class ForgeHooks {
    private ForgeHooks() {
    }

    public static int getBurnTime(ItemStack stack, RecipeType<?> type) {
        if (stack.isEmpty()) {
            return 0;
        }
        Integer ticks = FuelRegistry.INSTANCE.get(stack.getItem());
        return ticks == null ? 0 : ticks;
    }

    public static void dropResources(BlockState state, ServerLevel level, BlockPos pos, BlockEntity blockEntity,
                                     Entity breaker, ItemStack tool, boolean experience) {
        Block.getDrops(state, level, pos, blockEntity, breaker, tool)
                .forEach(stack -> Block.popResource(level, pos, stack));
        state.spawnAfterBreak(level, pos, tool, experience);
    }

    public static boolean isCorrectToolForDrops(BlockState state, Player player) {
        return player.hasCorrectToolForDrops(state);
    }

    public static boolean canContinueUsing(ItemStack from, ItemStack to) {
        return !from.isEmpty() && !to.isEmpty() && from.getItem().canContinueUsing(from, to);
    }

    public static boolean onTravelToDimension(Entity entity, ResourceKey<Level> target) {
        return !GAME_BUS.post(new EntityTravelToDimensionEvent(entity, target));
    }

    public static void onLivingJump(LivingEntity entity) {
        GAME_BUS.post(new LivingEvent.LivingJumpEvent(entity));
    }

    public static float[] onLivingFall(LivingEntity entity, float distance, float multiplier) {
        LivingFallEvent event = new LivingFallEvent(entity, distance, multiplier);
        if (GAME_BUS.post(event)) {
            return null;
        }
        return new float[] { event.getDistance(), event.getDamageMultiplier() };
    }

    public static LivingChangeTargetEvent onLivingChangeTarget(LivingEntity entity, LivingEntity target,
                                                              LivingChangeTargetEvent.ILivingTargetType reason) {
        LivingChangeTargetEvent event = new LivingChangeTargetEvent(entity, target, reason);
        GAME_BUS.post(event);
        return event;
    }

    public static PlayerInteractEvent.LeftClickBlock onLeftClickBlock(Player player, BlockPos pos, Direction face,
                                                                    ServerboundPlayerActionPacket.Action action) {
        var event = new PlayerInteractEvent.LeftClickBlock(player, pos, face,
                PlayerInteractEvent.LeftClickBlock.Action.convert(action));
        GAME_BUS.post(event);
        return event;
    }

    public static PlayerInteractEvent.RightClickBlock onRightClickBlock(Player player, InteractionHand hand,
                                                                      BlockPos pos, BlockHitResult hit) {
        var event = new PlayerInteractEvent.RightClickBlock(player, hand, pos, hit);
        GAME_BUS.post(event);
        return event;
    }

    public static ItemEntity onPlayerTossEvent(Player player, ItemStack stack, boolean includeName) {
        // ServerPlayer.drop 已经把掉落物放进世界。
        return player.drop(stack, false, includeName);
    }
}
