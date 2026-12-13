package com.flameforge.essentialcraft5.shim.core.trinkets.migration;

import java.util.Map;

import com.flameforge.essentialcraft5.shim.core.ShimLoading;
import com.flameforge.essentialcraft5.shim.event.entity.player.PlayerEvent;
import com.flameforge.essentialcraft5.shim.eventbus.api.EventPriority;
import com.google.common.collect.MapMaker;
import dev.emi.trinkets.api.TrinketsApi;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.Tag;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.Entity;

public final class TrinketMigration {
    private static final String ROOT = "ForgeCaps";
    private static final String CURIOS = "curios:inventory";

    // 重生会复用实体 id，原玩家在复制后也可能被保存。
    private static final Map<ServerPlayer, Pending> PENDING = new MapMaker().weakKeys().makeMap();

    private TrinketMigration() {
    }

    public static void register() {
        ShimLoading.GAME_BUS.addListener(EventPriority.HIGHEST, false, PlayerEvent.PlayerLoggedInEvent.class, event -> {
            if (event.getEntity() instanceof ServerPlayer player) {
                migrate(player);
            }
        });
    }

    public static void read(Entity entity, CompoundTag data) {
        if (!(entity instanceof ServerPlayer player)) {
            return;
        }
        Tag saved = data.getCompound(ROOT).get(CURIOS);
        if (saved == null) {
            PENDING.remove(player);
        } else {
            PENDING.put(player, new Pending(saved.copy()));
        }
    }

    public static void copy(ServerPlayer original, ServerPlayer player) {
        Pending pending = PENDING.get(original);
        if (pending != null && original != player) {
            PENDING.putIfAbsent(player, pending.copy());
        }
    }

    public static void write(Entity entity, CompoundTag data) {
        if (!(entity instanceof ServerPlayer player)) {
            return;
        }
        Pending pending = PENDING.get(player);
        if (pending == null) {
            return;
        }
        // 容器会反复写出读档时缓存的未知键。即使已迁完，每次保存也要覆盖这个旧副本。
        CompoundTag container = data.getCompound(ROOT);
        if (pending.remaining == null) {
            container.remove(CURIOS);
        } else {
            container.put(CURIOS, pending.remaining.copy());
        }
        if (container.isEmpty()) {
            data.remove(ROOT);
        } else {
            data.put(ROOT, container);
        }
    }

    public static void migrate(ServerPlayer player) {
        Pending pending = PENDING.get(player);
        if (pending == null || pending.attempted || TrinketsApi.TRINKET_COMPONENT.maybeGet(player).isEmpty()) {
            return;
        }
        pending.attempted = true;
        if (pending.remaining != null && CuriosTransfer.move(player, pending.remaining)) {
            pending.remaining = null;
        }
    }

    private static final class Pending {
        private Tag remaining;
        private boolean attempted;

        Pending(Tag remaining) {
            this.remaining = remaining;
        }

        Pending copy() {
            Pending copy = new Pending(remaining == null ? null : remaining.copy());
            copy.attempted = attempted;
            return copy;
        }
    }
}
