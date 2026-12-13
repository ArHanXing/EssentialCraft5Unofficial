package com.flameforge.essentialcraft5.hoanna.portal;

import com.flameforge.essentialcraft5.matrix.MatrixRank;
import com.flameforge.essentialcraft5.registry.ECHoanna;
import com.flameforge.essentialcraft5.registry.ECHoannaPortal;
import net.minecraft.core.BlockPos;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.player.Player;
import net.neoforged.neoforge.event.entity.player.PlayerEvent;
import net.neoforged.neoforge.event.server.ServerStoppedEvent;

import java.util.HashMap;
import java.util.Map;
import java.util.UUID;
import net.neoforged.neoforge.event.tick.PlayerTickEvent;

// entityInside 一刻里可能被调好几次（门宽 2 格时每格一次、移动包也会走一遍），同一刻只算一次；到点在 PlayerTickEvent 里换维度，不在 entityInside 里换。
// 站在门里期间冷却不减、而且不低于 MIN_HELD_COOLDOWN：到了对面站在门里不会被立刻送回去，得先走出来。
// 门关了只挡主世界这头，海纳尔那边照常计时，已经在海纳尔的人能回来。
// 预加载每人每个冷却周期至多一次，只对真在玩家列表里的人做：GameTest 的测试玩家不会去生成海纳尔区块。
public final class HoannaPortalTracker {

    public static final int MIN_HELD_COOLDOWN = 20;
    public static final int HINT_INTERVAL = 60;
    // 同原版 Entity.handleNetherPortal
    public static final int DECAY_PER_TICK = 4;

    private static final Map<UUID, Entry> ENTRIES = new HashMap<>();
    private static final Map<UUID, Long> LAST_PRELOAD = new HashMap<>();
    private static final Map<UUID, Long> LAST_HINT = new HashMap<>();

    private static final class Entry {
        BlockPos entrance = BlockPos.ZERO;
        long lastInside = Long.MIN_VALUE;
        int count;
        int heldCooldown;
        int heldTicks;
        boolean cooldownHinted;
    }

    private HoannaPortalTracker() {
    }

    public static int waitTicks(Player player) {
        return player.getAbilities().invulnerable ? 1 : ECHoannaPortal.Config.waitTicks();
    }

    public static void inside(ServerPlayer player, BlockPos pos) {
        long now = player.level().getGameTime();
        // 开关关掉只挡主世界这头：已经在海纳尔的人照样计时、照样能回来
        if (!ECHoannaPortal.Config.portalEnabledIn(player.level())) {
            hint(player, now, "message.essentialcraft5.hoanna.disabled");
            return;
        }
        if (player.isPassenger() || player.isVehicle()) {
            hint(player, now, "message.essentialcraft5.hoanna.riding");
            return;
        }
        ServerLevel dest = HoannaTeleport.destination(player.serverLevel());
        if (dest != null && !player.canChangeDimensions(player.level(), dest)) {
            return;
        }
        Entry entry = ENTRIES.computeIfAbsent(player.getUUID(), id -> new Entry());
        if (entry.lastInside == now) {
            return;
        }
        entry.lastInside = now;
        entry.entrance = pos.immutable();
        if (player.isOnPortalCooldown()) {
            if (entry.heldCooldown == 0) {
                entry.heldCooldown = Math.max(player.getPortalCooldown(), MIN_HELD_COOLDOWN);
            }
            player.setPortalCooldown(entry.heldCooldown);
            entry.count = 0;
            if (++entry.heldTicks >= waitTicks(player) + MIN_HELD_COOLDOWN && !entry.cooldownHinted) {
                entry.cooldownHinted = true;
                hint(player, now, "message.essentialcraft5.hoanna.cooldown");
            }
            return;
        }
        entry.heldCooldown = 0;
        entry.heldTicks = 0;
        entry.count = Math.min(entry.count + 1, waitTicks(player));
        if (entry.count == 1) {
            preload(player, now);
        }
    }

    public static void onPlayerTick(PlayerTickEvent.Post event) {
        if (event.getEntity().level().isClientSide() || !(event.getEntity() instanceof ServerPlayer player)) {
            return;
        }
        Entry entry = ENTRIES.get(player.getUUID());
        if (entry == null) {
            return;
        }
        long now = player.level().getGameTime();
        if (entry.lastInside != now) {
            entry.heldCooldown = 0;
            entry.heldTicks = 0;
            entry.cooldownHinted = false;
            entry.count -= DECAY_PER_TICK;
            if (entry.count <= 0) {
                ENTRIES.remove(player.getUUID());
            }
            return;
        }
        if (entry.count > 0 && entry.count >= waitTicks(player)) {
            ENTRIES.remove(player.getUUID());
            HoannaTeleport.travel(player, entry.entrance);
        }
    }

    public static void onLoggedOut(PlayerEvent.PlayerLoggedOutEvent event) {
        forget(event.getEntity().getUUID());
        LAST_PRELOAD.remove(event.getEntity().getUUID());
    }

    public static void onChangedDimension(PlayerEvent.PlayerChangedDimensionEvent event) {
        ENTRIES.remove(event.getEntity().getUUID());
    }

    public static void onServerStopped(ServerStoppedEvent event) {
        ENTRIES.clear();
        LAST_PRELOAD.clear();
        LAST_HINT.clear();
    }

    public static int count(UUID player) {
        Entry entry = ENTRIES.get(player);
        return entry == null ? 0 : entry.count;
    }

    public static boolean isTracked(UUID player) {
        return ENTRIES.containsKey(player);
    }

    public static void forget(UUID player) {
        ENTRIES.remove(player);
        LAST_HINT.remove(player);
    }

    private static void preload(ServerPlayer player, long now) {
        if (!ECHoannaPortal.Config.preload() || player.server.getPlayerList().getPlayer(player.getUUID()) != player) {
            return;
        }
        // 矩阵阶不够、到点也传不过去的人不预加载对面，判定在 HoannaTeleport.travel
        if (!ECHoanna.isHoanna(player.level()) && !MatrixRank.mayEnterHoanna(player)) {
            return;
        }
        Long last = LAST_PRELOAD.get(player.getUUID());
        if (last != null && now - last < ECHoannaPortal.Config.cooldownTicks()) {
            return;
        }
        LAST_PRELOAD.put(player.getUUID(), now);
        HoannaTeleport.preload(player);
    }

    private static void hint(ServerPlayer player, long now, String key) {
        Long last = LAST_HINT.get(player.getUUID());
        if (last != null && now - last < HINT_INTERVAL && now >= last) {
            return;
        }
        LAST_HINT.put(player.getUUID(), now);
        HoannaTeleport.hint(player, key);
    }
}
