package com.flameforge.essentialcraft5.shim.common;

import com.flameforge.essentialcraft5.shim.event.entity.EntityTravelToDimensionEvent;
import com.flameforge.essentialcraft5.shim.event.entity.living.LivingChangeTargetEvent;
import com.flameforge.essentialcraft5.shim.event.entity.living.LivingEvent;
import com.flameforge.essentialcraft5.shim.event.entity.living.LivingFallEvent;
import com.flameforge.essentialcraft5.shim.event.entity.player.PlayerInteractEvent;
import com.flameforge.essentialcraft5.shim.client.ClientHooks;
import com.flameforge.essentialcraft5.shim.fml.loading.FMLEnvironment;
import com.flameforge.essentialcraft5.shim.server.ServerLifecycleHooks;
import net.minecraft.core.HolderLookup;
import net.minecraft.core.Registry;
import net.minecraft.server.MinecraftServer;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.network.protocol.game.ServerboundPlayerActionPacket;
import net.minecraft.resources.ResourceKey;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.item.ItemEntity;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.Level;
import net.minecraft.world.phys.BlockHitResult;

import static com.flameforge.essentialcraft5.shim.core.ShimLoading.GAME_BUS;

public final class CommonHooks {
    private CommonHooks() {
    }

    public static <T> HolderLookup.RegistryLookup<T> resolveLookup(ResourceKey<? extends Registry<T>> key) {
        MinecraftServer server = ServerLifecycleHooks.getCurrentServer();
        if (server != null) {
            return server.registryAccess().lookup(key).orElse(null);
        }
        return FMLEnvironment.dist.isClient() ? ClientHooks.resolveLookup(key) : null;
    }

    public static boolean canContinueUsing(ItemStack from, ItemStack to) {
        return !from.isEmpty() && !to.isEmpty() && from.getItem().canContinueUsing(from, to);
    }

    public static boolean onTravelToDimension(Entity entity, ResourceKey<Level> target) {
        return !GAME_BUS.post(new EntityTravelToDimensionEvent(entity, target)).isCanceled();
    }

    public static void onLivingJump(LivingEntity entity) {
        GAME_BUS.post(new LivingEvent.LivingJumpEvent(entity));
    }

    public static float[] onLivingFall(LivingEntity entity, float distance, float multiplier) {
        LivingFallEvent event = new LivingFallEvent(entity, distance, multiplier);
        if (GAME_BUS.post(event).isCanceled()) {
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
