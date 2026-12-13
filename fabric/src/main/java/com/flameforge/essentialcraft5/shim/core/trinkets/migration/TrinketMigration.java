package com.flameforge.essentialcraft5.shim.core.trinkets.migration;

import java.util.Map;

import com.flameforge.essentialcraft5.shim.bus.api.EventPriority;
import com.flameforge.essentialcraft5.shim.core.ShimLoading;
import com.flameforge.essentialcraft5.shim.event.entity.player.PlayerEvent;
import com.google.common.collect.MapMaker;
import dev.emi.trinkets.api.TrinketsApi;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.Tag;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.Entity;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

public final class TrinketMigration {
    private static final Logger LOGGER = LoggerFactory.getLogger("essentialcraft5/trinkets");
    private static final String ROOT = "neoforge:attachments";
    private static final String CURIOS = "curios:inventory";
    private static final String FORGE = "ForgeCaps";
    private static final String PLAYER_DATA = "essentialcraft5:player_data";
    private static final Map<ServerPlayer, CompoundTag> BEFORE = new MapMaker().weakKeys().makeMap();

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

    // 旧版升级器会整批转换物品并删除 ForgeCaps。先留下原件，等能核对注册表时逐件转换。
    public static void beforeLegacy(Entity entity, CompoundTag data) {
        if (!(entity instanceof ServerPlayer player)) {
            return;
        }
        BEFORE.remove(player);
        if (!data.contains(FORGE, Tag.TAG_COMPOUND)) {
            return;
        }
        CompoundTag caps = data.getCompound(FORGE);
        CompoundTag passthrough = caps.copy();
        if (caps.contains(PLAYER_DATA, Tag.TAG_COMPOUND) && !data.getCompound(ROOT).contains(PLAYER_DATA)) {
            passthrough.remove(PLAYER_DATA);
        }
        if (!passthrough.isEmpty()) {
            BEFORE.put(player, passthrough);
        }
        if (caps.contains(CURIOS)) {
            CompoundTag other = caps.copy();
            other.remove(CURIOS);
            data.put(FORGE, other);
        }
    }

    public static void read(Entity entity, CompoundTag data) {
        if (!(entity instanceof ServerPlayer player)) {
            return;
        }
        Tag saved = data.getCompound(ROOT).get(CURIOS);
        CompoundTag passthrough = BEFORE.remove(player);
        if (saved == null && passthrough == null) {
            PENDING.remove(player);
        } else {
            PENDING.put(player, new Pending(saved == null ? null : saved.copy(), passthrough));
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
        if (pending.forge != null) {
            CompoundTag caps = data.getCompound(FORGE);
            if (pending.ownsForge) {
                caps.remove(CURIOS);
            }
            for (String key : pending.forge.getAllKeys()) {
                if (!caps.contains(key)) {
                    caps.put(key, pending.forge.get(key).copy());
                }
            }
            if (caps.isEmpty()) {
                data.remove(FORGE);
            } else {
                data.put(FORGE, caps);
            }
        }
        if (!pending.ownsAttachment) {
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
        if (pending.forge != null && pending.forge.contains(CURIOS)) {
            if (pending.ownsAttachment) {
                LOGGER.warn("Both Forge and NeoForge contain a Curios inventory for {}. Both copies were kept.", player.getUUID());
                return;
            }
            if (CuriosTransfer.move(player, pending.forge.get(CURIOS))) {
                pending.forge.remove(CURIOS);
            }
            return;
        }
        if (pending.remaining != null && CuriosTransfer.move(player, pending.remaining)) {
            pending.remaining = null;
        }
    }

    private static final class Pending {
        private Tag remaining;
        private final CompoundTag forge;
        private final boolean ownsAttachment;
        private final boolean ownsForge;
        private boolean attempted;

        Pending(Tag remaining, CompoundTag forge) {
            this(remaining, forge, remaining != null, forge != null && forge.contains(CURIOS));
        }

        private Pending(Tag remaining, CompoundTag forge, boolean ownsAttachment, boolean ownsForge) {
            this.remaining = remaining;
            this.forge = forge;
            this.ownsAttachment = ownsAttachment;
            this.ownsForge = ownsForge;
        }

        Pending copy() {
            Pending copy = new Pending(remaining == null ? null : remaining.copy(),
                    forge == null ? null : forge.copy(), ownsAttachment, ownsForge);
            copy.attempted = attempted;
            return copy;
        }
    }
}
