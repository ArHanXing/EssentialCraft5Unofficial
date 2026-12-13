package com.flameforge.essentialcraft5.util;

import com.flameforge.essentialcraft5.EssentialCraft5;
import com.flameforge.essentialcraft5.blockentity.ForceDomeBlockEntity;
import com.flameforge.essentialcraft5.registry.ECForceDome;
import it.unimi.dsi.fastutil.longs.Long2LongMap;
import it.unimi.dsi.fastutil.longs.Long2LongOpenHashMap;
import it.unimi.dsi.fastutil.longs.Long2ObjectOpenHashMap;
import net.minecraft.resources.ResourceKey;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.util.Mth;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.Mob;
import net.minecraft.world.entity.MobCategory;
import net.minecraft.world.entity.MobSpawnType;
import net.minecraft.world.level.ChunkPos;
import net.minecraft.world.level.Level;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.common.Tags;
import net.neoforged.neoforge.event.entity.living.FinalizeSpawnEvent;
import net.neoforged.neoforge.event.entity.living.MobSpawnEvent;
import net.neoforged.neoforge.event.server.ServerStoppedEvent;
import net.neoforged.bus.api.EventPriority;
import net.neoforged.bus.api.SubscribeEvent;
import org.jetbrains.annotations.Nullable;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.IdentityHashMap;
import java.util.List;
import java.util.Map;

// 每个世界一张区块 → 覆盖它的穹顶，刷怪检查只做一次哈希查找加距离比较；领地结论和付费（每秒续一次）都没过期才拦。
// MRU 不够、红石暂停、还没确认这种来回跳的状态只把 paidUntil 置成没付，登记留着，免得每秒整份重建快照。
// 查询可能来自世界生成的工作线程（CHUNK_GENERATION 的初始刷怪），所以只读不可变快照：登记、撤掉在主线程整份重建，写进 volatile。
// 巡逻队和幻翼不经过 SpawnPlacementCheck，走 FinalizeSpawn 的 setSpawnCancelled；两个监听器都在 LOW，别的模组先决定。
public final class ForceDomeIndex {

    // paidUntil 任何线程都读、主线程写；其余字段只在主线程上碰
    public static final class Handle {
        // 不含这一刻；没付是 Long.MIN_VALUE
        volatile long paidUntil = Long.MIN_VALUE;
        @Nullable
        private ResourceKey<Level> dimension;
        private double centerX;
        private double centerZ;
        private double radiusSq;
        private final Long2LongOpenHashMap chunks = new Long2LongOpenHashMap();

        public void setPaidUntil(long gameTime) {
            paidUntil = gameTime;
        }

        public long paidUntil() {
            return paidUntil;
        }
    }

    private record Cover(Handle handle, double centerX, double centerZ, double radiusSq, long claimUntil) {
    }

    // 登记、撤掉、重建都在类锁里，几个维度的穹顶会同时来
    private static final Map<Handle, Boolean> ACTIVE = new IdentityHashMap<>();
    // 整份不可变，换引用发布，所有线程读
    private static volatile Map<ResourceKey<Level>, Long2ObjectOpenHashMap<Cover[]>> snapshot = Map.of();
    // 只在主线程改；GameTest 用它断言来回跳的穹顶不重建
    private static int rebuilds;

    private ForceDomeIndex() {
    }

    // 主线程调；chunks 为空等于 withdraw
    public static synchronized void publish(Handle handle, ResourceKey<Level> dimension, double centerX, double centerZ, int radius, Long2LongMap chunks) {
        if (chunks.isEmpty()) {
            withdraw(handle);
            return;
        }
        double radiusSq = (double) radius * radius;
        if (ACTIVE.containsKey(handle) && dimension == handle.dimension && centerX == handle.centerX && centerZ == handle.centerZ
                && radiusSq == handle.radiusSq && handle.chunks.equals(chunks)) {
            return;
        }
        handle.dimension = dimension;
        handle.centerX = centerX;
        handle.centerZ = centerZ;
        handle.radiusSq = radiusSq;
        handle.chunks.clear();
        handle.chunks.putAll(chunks);
        ACTIVE.put(handle, Boolean.TRUE);
        rebuild();
    }

    // 主线程调
    public static synchronized void withdraw(Handle handle) {
        handle.paidUntil = Long.MIN_VALUE;
        if (ACTIVE.remove(handle) != null) {
            handle.chunks.clear();
            handle.dimension = null;
            rebuild();
        }
    }

    public static synchronized int publishedChunks(Handle handle) {
        return ACTIVE.containsKey(handle) && handle.paidUntil != Long.MIN_VALUE ? handle.chunks.size() : 0;
    }

    public static synchronized int rebuildsForTest() {
        return rebuilds;
    }

    // 任何线程都能调；gameTime 是世界的游戏时间，各维度共用一个
    public static boolean covers(ResourceKey<Level> dimension, long gameTime, double x, double z) {
        Map<ResourceKey<Level>, Long2ObjectOpenHashMap<Cover[]>> current = snapshot;
        if (current.isEmpty()) {
            return false;
        }
        Long2ObjectOpenHashMap<Cover[]> chunks = current.get(dimension);
        if (chunks == null) {
            return false;
        }
        Cover[] covers = chunks.get(ChunkPos.asLong(Mth.floor(x) >> 4, Mth.floor(z) >> 4));
        if (covers == null) {
            return false;
        }
        for (Cover cover : covers) {
            if (gameTime >= cover.claimUntil() || gameTime >= cover.handle().paidUntil) {
                continue;
            }
            double dx = x - cover.centerX();
            double dz = z - cover.centerZ();
            if (dx * dx + dz * dz <= cover.radiusSq()) {
                return true;
            }
        }
        return false;
    }

    // 主线程调
    private static void rebuild() {
        rebuilds++;
        Map<ResourceKey<Level>, Map<Long, List<Cover>>> building = new HashMap<>();
        for (Handle handle : ACTIVE.keySet()) {
            if (handle.dimension == null) {
                continue;
            }
            Map<Long, List<Cover>> perChunk = building.computeIfAbsent(handle.dimension, key -> new HashMap<>());
            for (Long2LongMap.Entry entry : handle.chunks.long2LongEntrySet()) {
                perChunk.computeIfAbsent(entry.getLongKey(), key -> new ArrayList<>(1))
                        .add(new Cover(handle, handle.centerX, handle.centerZ, handle.radiusSq, entry.getLongValue()));
            }
        }
        Map<ResourceKey<Level>, Long2ObjectOpenHashMap<Cover[]>> next = new HashMap<>();
        for (Map.Entry<ResourceKey<Level>, Map<Long, List<Cover>>> world : building.entrySet()) {
            Long2ObjectOpenHashMap<Cover[]> chunks = new Long2ObjectOpenHashMap<>(world.getValue().size());
            for (Map.Entry<Long, List<Cover>> chunk : world.getValue().entrySet()) {
                chunks.put(chunk.getKey().longValue(), chunk.getValue().toArray(new Cover[0]));
            }
            next.put(world.getKey(), chunks);
        }
        snapshot = next.isEmpty() ? Map.of() : next;
    }

    // 关服全部撤掉，单人换存档不带过去
    private static synchronized void clear() {
        for (Handle handle : ACTIVE.keySet()) {
            handle.paidUntil = Long.MIN_VALUE;
            handle.chunks.clear();
            handle.dimension = null;
        }
        ACTIVE.clear();
        snapshot = Map.of();
    }

    // 不看位置，任何线程都能调
    public static boolean handles(EntityType<?> type, MobSpawnType spawnType) {
        return type.getCategory() == MobCategory.MONSTER
                && ForceDomeBlockEntity.Config.spawnTypes().contains(spawnType)
                && !type.is(Tags.EntityTypes.BOSSES)
                && !type.is(ECForceDome.DOME_EXEMPT);
    }

    // 类名带模块前缀，免得和同包的事件类撞名
    @EventBusSubscriber(modid = EssentialCraft5.MODID)
    public static final class ForceDomeEvents {

        private ForceDomeEvents() {
        }

        // 巡逻队和幻翼不经过这里，见 forceDomeFinalizeSpawn
        @SubscribeEvent(priority = EventPriority.LOW)
        public static void forceDomeSpawnPlacement(MobSpawnEvent.SpawnPlacementCheck event) {
            if (event.getResult() == MobSpawnEvent.SpawnPlacementCheck.Result.FAIL || snapshot.isEmpty() || !handles(event.getEntityType(), event.getSpawnType())) {
                return;
            }
            ServerLevel level = event.getLevel().getLevel();
            if (covers(level.dimension(), level.getGameTime(), event.getPos().getX() + 0.5D, event.getPos().getZ() + 0.5D)) {
                event.setResult(MobSpawnEvent.SpawnPlacementCheck.Result.FAIL);
            }
        }

        // 收已取消的事件：FinalizeSpawn 被取消只表示跳过 finalizeSpawn，实体照样生成，判的是 isSpawnCancelled。
        // 已经进了世界的实体不能再标，NeoForge 会抛异常。
        @SubscribeEvent(priority = EventPriority.LOW, receiveCanceled = true)
        public static void forceDomeFinalizeSpawn(FinalizeSpawnEvent event) {
            if (event.isSpawnCancelled() || snapshot.isEmpty()) {
                return;
            }
            Mob mob = event.getEntity();
            if (mob.isAddedToLevel() || !handles(mob.getType(), event.getSpawnType())) {
                return;
            }
            ServerLevel level = event.getLevel().getLevel();
            if (covers(level.dimension(), level.getGameTime(), event.getX(), event.getZ())) {
                event.setSpawnCancelled(true);
            }
        }

        @SubscribeEvent
        public static void forceDomeServerStopped(ServerStoppedEvent event) {
            clear();
            ForceDomeBlockEntity.clearLoaded();
        }
    }
}
