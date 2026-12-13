package com.flameforge.essentialcraft5.shim.core.wire;

import com.flameforge.essentialcraft5.api.event.ProtectionProbeEvent;
import com.flameforge.essentialcraft5.shim.common.util.BlockSnapshot;
import com.flameforge.essentialcraft5.shim.eventbus.api.EventPriority;
import com.flameforge.essentialcraft5.shim.event.level.BlockEvent;
import com.mojang.authlib.GameProfile;
import com.mojang.logging.LogUtils;
import net.fabricmc.fabric.api.event.player.PlayerBlockBreakEvents;
import net.fabricmc.loader.api.FabricLoader;
import net.minecraft.core.BlockPos;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.state.BlockState;
import org.slf4j.Logger;

import java.lang.invoke.MethodHandle;
import java.lang.invoke.MethodHandles;
import java.lang.invoke.MethodType;
import java.util.List;
import java.util.concurrent.atomic.AtomicBoolean;

import static com.flameforge.essentialcraft5.shim.core.ShimLoading.GAME_BUS;

public final class ProtectionChecks {
    private record Probe(Level level, Player player, BlockPos pos) {
    }

    private static final Logger LOG = LogUtils.getLogger();
    private static final ThreadLocal<Probe> ACTIVE = new ThreadLocal<>();
    private static final AtomicBoolean WARNED = new AtomicBoolean();
    private static final boolean CLAIMS = FabricLoader.getInstance().isModLoaded("common-protection-api");

    private ProtectionChecks() {
    }

    public static void register() {
        GAME_BUS.addListener(EventPriority.HIGHEST, false, BlockEvent.BreakEvent.class, ProtectionChecks::breakEvent);
        GAME_BUS.addListener(EventPriority.HIGHEST, false, BlockEvent.EntityPlaceEvent.class, ProtectionChecks::placeEvent);
    }

    static boolean querying(Level level, Player player, BlockPos pos) {
        Probe probe = ACTIVE.get();
        return probe != null && probe.level() == level && probe.player() == player && probe.pos().equals(pos);
    }

    private static void breakEvent(BlockEvent.BreakEvent event) {
        if (event.ec5$fromFabric() || !(event.getLevel() instanceof ServerLevel level)
                || !(event.getPlayer() instanceof ServerPlayer player)) {
            return;
        }
        if (!allows(level, player, event.getPos(), event.getState(), false, event instanceof ProtectionProbeEvent)) {
            event.setCanceled(true);
        }
    }

    private static void placeEvent(BlockEvent.EntityPlaceEvent event) {
        if (!(event.getEntity() instanceof ServerPlayer player)) {
            return;
        }
        List<BlockSnapshot> snapshots = event instanceof BlockEvent.EntityMultiPlaceEvent multi
                ? multi.getReplacedBlockSnapshots() : List.of(event.getBlockSnapshot());
        for (var snapshot : snapshots) {
            if (snapshot.getLevel() instanceof ServerLevel level
                    && !allows(level, player, snapshot.getPos(), snapshot.getReplacedBlock(), true, false)) {
                event.setCanceled(true);
                return;
            }
        }
    }

    private static boolean allows(ServerLevel level, ServerPlayer player, BlockPos pos, BlockState state,
                                  boolean placing, boolean interaction) {
        if (querying(level, player, pos)) {
            return false;
        }
        Probe previous = ACTIVE.get();
        ACTIVE.set(new Probe(level, player, pos.immutable()));
        try {
            // 模拟探测只走破坏前回调，不能触发其他模组的实际使用或掉落逻辑。
            var blockEntity = state.hasBlockEntity() && level.getBlockState(pos) == state ? level.getBlockEntity(pos) : null;
            if (!PlayerBlockBreakEvents.BEFORE.invoker().beforeBlockBreak(level, player, pos, state, blockEntity)) {
                return false;
            }
            if (!CLAIMS) {
                return true;
            }
            return OptionalApi.check(placing ? OptionalApi.PLACE : OptionalApi.BREAK, level, pos, player)
                    && (!interaction || OptionalApi.check(OptionalApi.INTERACT, level, pos, player));
        } finally {
            if (previous == null) {
                ACTIVE.remove();
            } else {
                ACTIVE.set(previous);
            }
        }
    }

    private static final class OptionalApi {
        private static final MethodHandle BREAK = lookup("canBreakBlock");
        private static final MethodHandle PLACE = lookup("canPlaceBlock");
        private static final MethodHandle INTERACT = lookup("canInteractBlock");

        private static MethodHandle lookup(String operation) {
            try {
                Class<?> api = Class.forName("eu.pb4.common.protection.api.CommonProtection");
                return MethodHandles.publicLookup().findStatic(api, operation,
                        MethodType.methodType(boolean.class, Level.class, BlockPos.class, GameProfile.class, Player.class));
            } catch (ReflectiveOperationException | LinkageError cause) {
                warn(cause);
                return null;
            }
        }

        private static boolean check(MethodHandle method, Level level, BlockPos pos, Player player) {
            if (method == null) {
                return false;
            }
            try {
                return (boolean) method.invokeExact(level, pos, player.getGameProfile(), player);
            } catch (Throwable failure) {
                if (failure instanceof Error error && !(error instanceof LinkageError)) {
                    throw error;
                }
                warn(failure);
                return false;
            }
        }

        private static void warn(Throwable cause) {
            if (WARNED.compareAndSet(false, true)) {
                LOG.error("无法向 Common Protection API 确认操作权限，已拒绝改动", cause);
            }
        }
    }
}
