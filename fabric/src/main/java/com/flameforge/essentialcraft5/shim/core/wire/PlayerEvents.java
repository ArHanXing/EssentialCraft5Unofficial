package com.flameforge.essentialcraft5.shim.core.wire;

import com.flameforge.essentialcraft5.shim.common.ForgeHooks;
import com.flameforge.essentialcraft5.shim.core.ShimLoading;
import com.flameforge.essentialcraft5.shim.core.world.InteractionFrame;
import com.flameforge.essentialcraft5.shim.event.ItemAttributeModifierEvent;
import com.flameforge.essentialcraft5.shim.event.entity.player.AttackEntityEvent;
import com.flameforge.essentialcraft5.shim.event.entity.player.PlayerEvent;
import com.flameforge.essentialcraft5.shim.event.entity.player.PlayerInteractEvent;
import com.flameforge.essentialcraft5.shim.event.level.BlockEvent;
import com.flameforge.essentialcraft5.shim.event.level.LevelEvent;
import com.flameforge.essentialcraft5.shim.eventbus.api.Event.Result;
import net.fabricmc.fabric.api.entity.event.v1.ServerEntityWorldChangeEvents;
import net.fabricmc.fabric.api.entity.event.v1.ServerPlayerEvents;
import net.fabricmc.fabric.api.event.Event;
import net.fabricmc.fabric.api.event.lifecycle.v1.ServerWorldEvents;
import net.fabricmc.fabric.api.event.player.AttackBlockCallback;
import net.fabricmc.fabric.api.event.player.AttackEntityCallback;
import net.fabricmc.fabric.api.event.player.PlayerBlockBreakEvents;
import net.fabricmc.fabric.api.event.player.UseBlockCallback;
import net.fabricmc.fabric.api.item.v1.ModifyItemAttributeModifiersCallback;
import net.fabricmc.fabric.api.networking.v1.EntityTrackingEvents;
import net.fabricmc.fabric.api.networking.v1.ServerPlayConnectionEvents;
import net.minecraft.network.protocol.game.ServerboundPlayerActionPacket;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.item.context.UseOnContext;

import static com.flameforge.essentialcraft5.shim.core.ShimLoading.GAME_BUS;

public final class PlayerEvents {
    private PlayerEvents() {
    }

    public static void register() {
        ServerPlayConnectionEvents.DISCONNECT.register((handler, server) ->
                GAME_BUS.post(new PlayerEvent.PlayerLoggedOutEvent(handler.player)));
        ServerPlayerEvents.COPY_FROM.register((original, player, alive) ->
                GAME_BUS.post(new PlayerEvent.Clone(player, original, !alive)));
        ServerPlayerEvents.AFTER_RESPAWN.register((original, player, alive) ->
                GAME_BUS.post(new PlayerEvent.PlayerRespawnEvent(player, alive)));
        ServerEntityWorldChangeEvents.AFTER_PLAYER_CHANGE_WORLD.register((player, from, to) ->
                GAME_BUS.post(new PlayerEvent.PlayerChangedDimensionEvent(player, from.dimension(), to.dimension())));
        EntityTrackingEvents.START_TRACKING.register((target, player) ->
                GAME_BUS.post(new PlayerEvent.StartTracking(player, target)));
        EntityTrackingEvents.STOP_TRACKING.register((target, player) ->
                GAME_BUS.post(new PlayerEvent.StopTracking(player, target)));
        ServerWorldEvents.UNLOAD.register((server, level) -> GAME_BUS.post(new LevelEvent.Unload(level)));

        ModifyItemAttributeModifiersCallback.EVENT.register((stack, slot, modifiers) -> {
            var event = new ItemAttributeModifierEvent(stack, slot, modifiers);
            GAME_BUS.post(event);
            if (event.getModifiers() != event.getOriginalModifiers()) {
                modifiers.clear();
                modifiers.putAll(event.getModifiers());
            }
        });
        registerInteractions();
    }

    private static void registerInteractions() {
        // 领地保护先判，免得挖掘被拒还给饰品结算经验。
        var late = new ResourceLocation(ShimLoading.MOD_ID, "after_protection");
        PlayerBlockBreakEvents.BEFORE.addPhaseOrdering(Event.DEFAULT_PHASE, late);
        PlayerBlockBreakEvents.BEFORE.register(late, (level, player, pos, state, blockEntity) -> {
            if (ProtectionChecks.querying(level, player, pos)) {
                return true;
            }
            var event = new BlockEvent.BreakEvent(level, pos, state, player).ec5$checked();
            if (GAME_BUS.post(event)) {
                return false;
            }
            InteractionFrame.remember(event);
            return true;
        });

        AttackBlockCallback.EVENT.addPhaseOrdering(Event.DEFAULT_PHASE, late);
        AttackBlockCallback.EVENT.register(late, (player, level, hand, pos, face) -> {
            if (player.isSpectator()) {
                return InteractionResult.PASS;
            }
            var event = ForgeHooks.onLeftClickBlock(player, pos, face, ServerboundPlayerActionPacket.Action.START_DESTROY_BLOCK);
            InteractionFrame.remember(event);
            if (!player.isCreative() && event.getResult() == Result.DENY) {
                return InteractionResult.FAIL;
            }
            return interactionResult(event);
        });
        UseBlockCallback.EVENT.addPhaseOrdering(Event.DEFAULT_PHASE, late);
        UseBlockCallback.EVENT.register(late, (player, level, hand, hit) -> {
            if (player.isSpectator()) {
                return InteractionResult.PASS;
            }
            if (!level.mayInteract(player, hit.getBlockPos())) {
                return InteractionResult.FAIL;
            }
            var event = ForgeHooks.onRightClickBlock(player, hand, hit.getBlockPos(), hit);
            InteractionFrame.remember(event);
            if (event.isCanceled() || event.getUseItem() == Result.DENY) {
                return interactionResult(event);
            }
            return InteractionFrame.useFirst(event.getItemStack(), new UseOnContext(player, hand, hit));
        });
        AttackEntityCallback.EVENT.register((player, level, hand, target, hit) ->
                !player.isSpectator() && GAME_BUS.post(new AttackEntityEvent(player, target))
                        ? InteractionResult.FAIL : InteractionResult.PASS);
    }

    private static InteractionResult interactionResult(PlayerInteractEvent event) {
        if (!event.isCanceled()) {
            return InteractionResult.PASS;
        }
        // Fabric 的 PASS 会继续执行原版交互，不能用它表示取消。
        InteractionResult result = event.getCancellationResult();
        return result == InteractionResult.PASS ? InteractionResult.FAIL : result;
    }
}
