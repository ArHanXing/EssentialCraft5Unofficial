package com.flameforge.essentialcraft5.entity.mob;

import com.flameforge.essentialcraft5.EssentialCraft5;
import net.minecraft.core.BlockPos;
import net.minecraft.resources.ResourceKey;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.Mob;
import net.minecraft.world.entity.MobSpawnType;
import net.minecraft.world.entity.SpawnPlacements;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.LevelAccessor;
import net.minecraft.world.phys.AABB;
import net.minecraftforge.event.TickEvent;
import net.minecraftforge.event.server.ServerStoppedEvent;
import net.minecraftforge.eventbus.api.SubscribeEvent;
import net.minecraftforge.fml.common.Mod;

import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;
import java.util.function.IntSupplier;

// 附近上限按（维度, 类型, 区块坐标 / 4, 半径）缓存 CACHE_TICKS 刻：自然刷怪每刻对同一片地方反复问，每问一次就数一遍附近同种太贵。
// 按 64 × 64 方块的中心数，是近似值；一群同刻刷出来时用 tryReserve 预订，之后被别的条件拦下也不退，是压密度的节流，不是精确上限。
// 计时用服务器刻，不用各世界的 gameTime：插件建的世界各有一份时钟，和主世界差出几千万刻，条目要么永不过期、要么一建就被扫掉。
// 世界生成的工作线程上拿不到实体，返回 0；刷怪笼只看附近满没满、不占预订名额，它自己另有附近上限。
@Mod.EventBusSubscriber(modid = EssentialCraft5.MODID)
public final class MobSpawnRules {

    public static final int CACHE_TICKS = 40;
    private static final int PURGE_INTERVAL = 200;

    private record Key(ResourceKey<Level> dimension, EntityType<?> type, int cellX, int cellZ, int radius) {
    }

    private static final class Entry {
        final long expires;
        int count;

        Entry(long expires, int count) {
            this.expires = expires;
            this.count = count;
        }
    }

    /** 键里带维度：一个世界的条目只有它自己 tick 的线程读写，表本身几个世界可能同时在改 */
    private static final Map<Key, Entry> CACHE = new ConcurrentHashMap<>();
    private static int purgeTimer;

    private MobSpawnRules() {
    }

    public static int nearbyCount(LevelAccessor level, EntityType<?> type, BlockPos pos, int radius) {
        Entry entry = entry(level, type, pos, radius);
        return entry == null ? 0 : entry.count;
    }

    public static boolean tryReserve(LevelAccessor level, EntityType<?> type, BlockPos pos, int radius, int max) {
        if (max <= 0) {
            return false;
        }
        Entry entry = entry(level, type, pos, radius);
        if (entry == null) {
            return true;
        }
        if (entry.count >= max) {
            return false;
        }
        entry.count++;
        return true;
    }

    public static <T extends Mob> SpawnPlacements.SpawnPredicate<T> capped(SpawnPlacements.SpawnPredicate<T> base, IntSupplier radius, IntSupplier max) {
        return (type, level, spawnType, pos, random) -> {
            if (!base.test(type, level, spawnType, pos, random)) {
                return false;
            }
            int cap = max.getAsInt();
            if (spawnType == MobSpawnType.SPAWNER) {
                return cap > 0 && nearbyCount(level, type, pos, radius.getAsInt()) < cap;
            }
            return tryReserve(level, type, pos, radius.getAsInt(), cap);
        };
    }

    public static <T extends Mob> SpawnPlacements.SpawnPredicate<T> capped(SpawnPlacements.SpawnPredicate<T> base, int radius, int max) {
        return capped(base, () -> radius, () -> max);
    }

    public static int countExact(LevelAccessor level, EntityType<?> type, BlockPos pos, int radius) {
        if (!(level instanceof ServerLevel server) || !server.getServer().isSameThread()) {
            return 0;
        }
        double radiusSq = (double) radius * radius;
        AABB box = new AABB(pos).inflate(radius);
        return server.getEntities(type, box, entity -> entity.isAlive() && entity.distanceToSqr(pos.getX() + 0.5D, pos.getY() + 0.5D, pos.getZ() + 0.5D) <= radiusSq).size();
    }

    public static void clearCache() {
        CACHE.clear();
    }

    public static boolean isCached(LevelAccessor level, EntityType<?> type, BlockPos pos, int radius) {
        return level instanceof ServerLevel server && CACHE.containsKey(key(server, type, pos, radius));
    }

    public static void purgeExpired(MinecraftServer server) {
        long now = server.getTickCount();
        CACHE.values().removeIf(entry -> entry.expires <= now - CACHE_TICKS);
    }

    private static Key key(ServerLevel level, EntityType<?> type, BlockPos pos, int radius) {
        return new Key(level.dimension(), type, (pos.getX() >> 4) >> 2, (pos.getZ() >> 4) >> 2, radius);
    }

    private static Entry entry(LevelAccessor level, EntityType<?> type, BlockPos pos, int radius) {
        if (!(level instanceof ServerLevel server) || !server.getServer().isSameThread() || radius <= 0) {
            return null;
        }
        Key key = key(server, type, pos, radius);
        long now = server.getServer().getTickCount();
        Entry entry = CACHE.get(key);
        if (entry != null && entry.expires > now) {
            return entry;
        }
        entry = new Entry(now + CACHE_TICKS, count(server, type, key.cellX(), key.cellZ(), radius));
        CACHE.put(key, entry);
        return entry;
    }

    private static int count(ServerLevel level, EntityType<?> type, int cellX, int cellZ, int radius) {
        double centerX = cellX * 64 + 32;
        double centerZ = cellZ * 64 + 32;
        AABB box = new AABB(centerX - radius, level.getMinBuildHeight(), centerZ - radius,
                centerX + radius, level.getMaxBuildHeight(), centerZ + radius);
        return level.getEntities(type, box, Entity::isAlive).size();
    }

    @SubscribeEvent
    public static void onMobSpawnRulesTick(TickEvent.ServerTickEvent event) {
        if (event.phase != TickEvent.Phase.END || CACHE.isEmpty() || ++purgeTimer < PURGE_INTERVAL) {
            return;
        }
        purgeTimer = 0;
        purgeExpired(event.getServer());
    }

    @SubscribeEvent
    public static void onMobSpawnRulesStopped(ServerStoppedEvent event) {
        CACHE.clear();
        purgeTimer = 0;
    }
}
