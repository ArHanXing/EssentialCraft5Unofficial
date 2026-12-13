package com.flameforge.essentialcraft5.shim.core.wire;

import java.util.UUID;

import com.flameforge.essentialcraft5.shim.common.CommonHooks;
import com.flameforge.essentialcraft5.shim.core.ShimLoading;
import com.flameforge.essentialcraft5.shim.core.interaction.InteractionFrame;
import com.flameforge.essentialcraft5.shim.event.entity.player.AttackEntityEvent;
import com.flameforge.essentialcraft5.shim.event.entity.player.PlayerEvent;
import com.flameforge.essentialcraft5.shim.event.level.BlockEvent;
import com.flameforge.essentialcraft5.shim.event.level.LevelEvent;
import net.fabricmc.fabric.api.entity.event.v1.ServerEntityWorldChangeEvents;
import net.fabricmc.fabric.api.entity.event.v1.ServerPlayerEvents;
import net.fabricmc.fabric.api.event.Event;
import net.fabricmc.fabric.api.event.lifecycle.v1.ServerWorldEvents;
import net.fabricmc.fabric.api.event.player.AttackBlockCallback;
import net.fabricmc.fabric.api.event.player.AttackEntityCallback;
import net.fabricmc.fabric.api.event.player.PlayerBlockBreakEvents;
import net.fabricmc.fabric.api.event.player.UseBlockCallback;
import net.fabricmc.fabric.api.networking.v1.EntityTrackingEvents;
import net.minecraft.network.protocol.game.ServerboundPlayerActionPacket;
import net.minecraft.resources.ResourceKey;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.item.context.UseOnContext;
import net.minecraft.world.level.Level;

import static com.flameforge.essentialcraft5.shim.core.ShimLoading.GAME_BUS;

public final class PlayerEvents {
    private record Respawn(UUID player, ResourceKey<Level> from, ResourceKey<Level> to) {
    }

    private static final ThreadLocal<Respawn> RESPAWN = new ThreadLocal<>();

    private PlayerEvents() {
    }

    public static void register() {
        ServerPlayerEvents.JOIN.register(player -> GAME_BUS.post(new PlayerEvent.PlayerLoggedInEvent(player)));
        ServerPlayerEvents.LEAVE.register(player -> GAME_BUS.post(new PlayerEvent.PlayerLoggedOutEvent(player)));
        ServerPlayerEvents.COPY_FROM.register((original, player, alive) ->
                GAME_BUS.post(new PlayerEvent.Clone(player, original, !alive)));
        ServerPlayerEvents.AFTER_RESPAWN.register((original, player, alive) -> {
            GAME_BUS.post(new PlayerEvent.PlayerRespawnEvent(player, alive));
            if (original.serverLevel() != player.serverLevel()) {
                RESPAWN.set(new Respawn(player.getUUID(), original.level().dimension(), player.level().dimension()));
            }
        });
        ServerEntityWorldChangeEvents.AFTER_PLAYER_CHANGE_WORLD.register((player, from, to) -> {
            // 跨维度重生时 Fabric 紧接着会再报一次换世界。
            Respawn respawn = RESPAWN.get();
            if (respawn != null && respawn.player().equals(player.getUUID())
                    && respawn.from() == from.dimension() && respawn.to() == to.dimension()) {
                RESPAWN.remove();
                return;
            }
            GAME_BUS.post(new PlayerEvent.PlayerChangedDimensionEvent(player, from.dimension(), to.dimension()));
        });
        EntityTrackingEvents.START_TRACKING.register((target, player) ->
                GAME_BUS.post(new PlayerEvent.StartTracking(player, target)));
        EntityTrackingEvents.STOP_TRACKING.register((target, player) ->
                GAME_BUS.post(new PlayerEvent.StopTracking(player, target)));
        ServerWorldEvents.UNLOAD.register((server, level) -> GAME_BUS.post(new LevelEvent.Unload(level)));
        registerInteractions();
    }

    private static void registerInteractions() {
        var late = ResourceLocation.fromNamespaceAndPath(ShimLoading.MOD_ID, "after_protection");
        PlayerBlockBreakEvents.BEFORE.addPhaseOrdering(Event.DEFAULT_PHASE, late);
        PlayerBlockBreakEvents.BEFORE.register(late, (level, player, pos, state, blockEntity) -> {
            if (ProtectionChecks.querying(level, player, pos)) {
                return true;
            }
            var event = new BlockEvent.BreakEvent(level, pos, state, player).ec5$checked();
            return !GAME_BUS.post(event).isCanceled();
        });

        AttackBlockCallback.EVENT.addPhaseOrdering(Event.DEFAULT_PHASE, late);
        AttackBlockCallback.EVENT.register(late, (player, level, hand, pos, face) -> {
            if (player.isSpectator()) {
                return InteractionResult.PASS;
            }
            var event = CommonHooks.onLeftClickBlock(player, pos, face, ServerboundPlayerActionPacket.Action.START_DESTROY_BLOCK);
            InteractionFrame.remember(event);
            return event.isCanceled() ? InteractionResult.FAIL : InteractionResult.PASS;
        });
        UseBlockCallback.EVENT.addPhaseOrdering(Event.DEFAULT_PHASE, late);
        UseBlockCallback.EVENT.register(late, (player, level, hand, hit) -> {
            if (player.isSpectator()) {
                return InteractionResult.PASS;
            }
            if (!level.mayInteract(player, hit.getBlockPos())) {
                return InteractionResult.FAIL;
            }
            var event = CommonHooks.onRightClickBlock(player, hand, hit.getBlockPos(), hit);
            InteractionFrame.remember(event);
            if (event.isCanceled()) {
                return canceledResult(event.getCancellationResult());
            }
            if (event.getUseItem().isFalse()) {
                return InteractionResult.PASS;
            }
            return InteractionFrame.useFirst(event.getItemStack(), new UseOnContext(player, hand, hit));
        });
        AttackEntityCallback.EVENT.register((player, level, hand, target, hit) ->
                !player.isSpectator() && GAME_BUS.post(new AttackEntityEvent(player, target)).isCanceled()
                        ? InteractionResult.FAIL : InteractionResult.PASS);
    }

    private static InteractionResult canceledResult(InteractionResult result) {
        // Fabric 的 PASS 会继续执行原版交互，不能用它表示取消。
        return result == InteractionResult.PASS ? InteractionResult.FAIL : result;
    }
}
