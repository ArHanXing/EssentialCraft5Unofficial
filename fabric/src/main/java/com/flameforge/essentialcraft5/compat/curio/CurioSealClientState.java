package com.flameforge.essentialcraft5.compat.curio;

import java.util.HashSet;
import java.util.List;
import java.util.Set;
import java.util.UUID;

import com.flameforge.essentialcraft5.EssentialCraft5;
import com.flameforge.essentialcraft5.api.event.CurioSealEvent;
import com.flameforge.essentialcraft5.compat.CuriosCompat;
import com.flameforge.essentialcraft5.network.S2CCurioSealPacket;
import com.flameforge.essentialcraft5.network.S2CCurioSealSlotPacket;
import com.flameforge.essentialcraft5.shim.api.distmarker.Dist;
import com.flameforge.essentialcraft5.shim.client.event.ClientPlayerNetworkEvent;
import com.flameforge.essentialcraft5.shim.common.MinecraftForge;
import com.flameforge.essentialcraft5.shim.curios.api.CuriosApi;
import com.flameforge.essentialcraft5.shim.curios.api.type.inventory.IDynamicStackHandler;
import com.flameforge.essentialcraft5.shim.event.entity.EntityLeaveLevelEvent;
import com.flameforge.essentialcraft5.shim.event.level.LevelEvent;
import com.flameforge.essentialcraft5.shim.eventbus.api.SubscribeEvent;
import com.flameforge.essentialcraft5.shim.fml.common.Mod;
import net.minecraft.client.Minecraft;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.player.Player;

public final class CurioSealClientState {

    // 专用服也会查询空表，客户端类只让内层的事件订阅者加载。
    private static volatile Set<Integer> sealedIds = Set.of();
    private static volatile Set<UUID> marked = Set.of();
    private static volatile List<String> localSources = List.of();
    private static volatile int localMore;
    private static volatile boolean showroomSealed;
    private static volatile List<String> showroomSources = List.of();

    private CurioSealClientState() {
    }

    static boolean marked(UUID id) {
        return marked.contains(id);
    }

    static void mark(UUID id, boolean enabled) {
        if (marked.contains(id) == enabled) {
            return;
        }
        Set<UUID> next = new HashSet<>(marked);
        if (enabled) {
            next.add(id);
        } else {
            next.remove(id);
        }
        marked = Set.copyOf(next);
    }

    public static boolean isEmpty() {
        return sealedIds.isEmpty() && !showroomSealed;
    }

    public static boolean isSealed(int entityId) {
        return sealedIds.contains(entityId) || (showroomSealed && isLocalPlayerId(entityId));
    }

    public static List<String> localSources() {
        return showroomSealed ? showroomSources : localSources;
    }

    public static int localMoreSources() {
        return showroomSealed ? 0 : localMore;
    }

    public static void setShowroomSealed(boolean sealed, List<String> sources) {
        showroomSealed = sealed;
        showroomSources = List.copyOf(sources);
    }

    private static boolean isLocalPlayerId(int entityId) {
        return Client.localPlayerId() == entityId;
    }

    private static void set(int entityId, boolean sealed) {
        Set<Integer> current = sealedIds;
        if (current.contains(entityId) == sealed) {
            return;
        }
        Set<Integer> next = new HashSet<>(current);
        if (sealed) {
            next.add(entityId);
        } else {
            next.remove(entityId);
        }
        sealedIds = Set.copyOf(next);
    }

    private static void clear() {
        marked = Set.of();
        sealedIds = Set.of();
        localSources = List.of();
        localMore = 0;
    }

    @Mod.EventBusSubscriber(modid = EssentialCraft5.MODID, value = Dist.CLIENT)
    public static final class Client {

        private Client() {
        }

        static int localPlayerId() {
            Minecraft minecraft = Minecraft.getInstance();
            return minecraft.player == null ? Integer.MIN_VALUE : minecraft.player.getId();
        }

        public static void onPacket(S2CCurioSealPacket packet) {
            Minecraft minecraft = Minecraft.getInstance();
            ClientLevel level = minecraft.level;
            boolean was = sealedIds.contains(packet.entityId());
            set(packet.entityId(), packet.sealed());
            boolean local = minecraft.player != null && minecraft.player.getId() == packet.entityId();
            if (local) {
                localSources = packet.sealed() ? packet.sources() : List.of();
                localMore = packet.sealed() ? packet.moreSources() : 0;
            }
            Entity entity = level == null ? null : level.getEntity(packet.entityId());
            if (entity instanceof Player player) {
                CuriosCompat.invalidate(player);
                if (was && !packet.sealed()) {
                    CurioSlotCaches.resetAll(player);
                }
                if (was != packet.sealed()) {
                    MinecraftForge.EVENT_BUS.post(new CurioSealEvent(player, packet.sealed(), List.of(),
                            local ? packet.sources() : List.of(), local ? packet.moreSources() : 0));
                }
            }
        }

        public static void onSlotPacket(S2CCurioSealSlotPacket packet) {
            ClientLevel level = Minecraft.getInstance().level;
            if (level == null || !(level.getEntity(packet.entityId()) instanceof LivingEntity entity)) {
                return;
            }
            CuriosApi.getCuriosInventory(entity).ifPresent(inventory -> inventory.getStacksHandler(packet.curioId()).ifPresent(handler -> {
                IDynamicStackHandler stacks = handler.getStacks();
                if (packet.slot() >= 0 && packet.slot() < stacks.getSlots()) {
                    stacks.setStackInSlot(packet.slot(), packet.stack());
                }
            }));
            if (entity instanceof Player player) {
                CuriosCompat.invalidate(player);
            }
        }

        @SubscribeEvent
        public static void onCurioSealLoggingOut(ClientPlayerNetworkEvent.LoggingOut event) {
            clear();
        }

        @SubscribeEvent
        public static void onCurioSealLevelUnload(LevelEvent.Unload event) {
            if (event.getLevel().isClientSide()) {
                clear();
            }
        }

        @SubscribeEvent
        public static void onCurioSealEntityLeave(EntityLeaveLevelEvent event) {
            if (event.getLevel().isClientSide() && event.getEntity() instanceof Player player) {
                set(player.getId(), false);
                mark(player.getUUID(), false);
            }
        }
    }
}
