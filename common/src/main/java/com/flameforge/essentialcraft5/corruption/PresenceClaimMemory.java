package com.flameforge.essentialcraft5.corruption;

import com.flameforge.essentialcraft5.EssentialCraft5;
import com.flameforge.essentialcraft5.entity.MRUPresenceEntity;
import com.flameforge.essentialcraft5.util.ECProtection;
import net.minecraft.core.BlockPos;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.event.entity.player.PlayerEvent;
import net.neoforged.neoforge.event.server.ServerStartingEvent;
import net.neoforged.neoforge.event.server.ServerStoppedEvent;
import net.neoforged.bus.api.SubscribeEvent;

import java.util.Map;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;

// 不直接用 ECProtection 自己 200 刻的缓存：站在聚集体旁边的人每 10 秒就要被问一次，
// 每问一次都是以他的身份发一次破坏事件，混合端插件会发没有权限、记日志、算挂机。
@EventBusSubscriber(modid = EssentialCraft5.MODID)
public final class PresenceClaimMemory {

    public static final int REMEMBER_TICKS = 6000;
    /** 超过这么多条就先删过期的，还多就整个清掉（每名玩家身边通常只有几团） */
    private static final int LIMIT = 16384;
    private static final int SWEEP_INTERVAL = 1200;

    private record Key(UUID player, UUID presence) {
    }

    private record Entry(long cell, boolean allowed, int until) {
    }

    /** 各个世界的聚集体结算时都来查、来记 */
    private static final Map<Key, Entry> MEMORY = new ConcurrentHashMap<>();
    private static volatile int lastSweep;

    private PresenceClaimMemory() {
    }

    // UNKNOWN（区块没加载全、预算用完）不记
    public static ECProtection.Verdict check(ServerPlayer player, MRUPresenceEntity presence) {
        if (!(presence.level() instanceof ServerLevel level)) {
            return ECProtection.Verdict.DENY;
        }
        int now = level.getServer().getTickCount();
        sweep(now);
        BlockPos pos = presence.blockPosition();
        Key key = new Key(player.getUUID(), presence.getUUID());
        Entry entry = MEMORY.get(key);
        if (entry != null && entry.cell == pos.asLong() && entry.until - now > 0) {
            return entry.allowed ? ECProtection.Verdict.ALLOW : ECProtection.Verdict.DENY;
        }
        ECProtection.Verdict verdict = ECProtection.check(player, level, pos, presence);
        if (verdict != ECProtection.Verdict.UNKNOWN) {
            MEMORY.put(key, new Entry(pos.asLong(), verdict == ECProtection.Verdict.ALLOW, now + REMEMBER_TICKS));
        }
        return verdict;
    }

    public static void forget(UUID player) {
        MEMORY.keySet().removeIf(key -> key.player().equals(player));
    }

    public static int size() {
        return MEMORY.size();
    }

    public static void ageForTest(int ticks) {
        MEMORY.replaceAll((key, entry) -> new Entry(entry.cell, entry.allowed, entry.until - ticks));
    }

    private static void sweep(int now) {
        if (now - lastSweep < SWEEP_INTERVAL && MEMORY.size() <= LIMIT) {
            return;
        }
        lastSweep = now;
        MEMORY.values().removeIf(entry -> entry.until - now <= 0);
        if (MEMORY.size() > LIMIT) {
            MEMORY.clear();
        }
    }

    @SubscribeEvent
    public static void onPresenceClaimLogout(PlayerEvent.PlayerLoggedOutEvent event) {
        if (!event.getEntity().level().isClientSide) {
            forget(event.getEntity().getUUID());
        }
    }

    @SubscribeEvent
    public static void onPresenceClaimServerStarting(ServerStartingEvent event) {
        MEMORY.clear();
        lastSweep = 0;
    }

    @SubscribeEvent
    public static void onPresenceClaimServerStopped(ServerStoppedEvent event) {
        MEMORY.clear();
        lastSweep = 0;
    }
}
