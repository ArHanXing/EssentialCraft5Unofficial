package com.flameforge.essentialcraft5.entity;

import com.flameforge.essentialcraft5.EssentialCraft5;
import it.unimi.dsi.fastutil.longs.Long2ObjectOpenHashMap;
import net.minecraft.resources.ResourceKey;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.level.ChunkPos;
import net.minecraft.world.level.Level;
import net.minecraft.world.phys.Vec3;
import net.minecraftforge.event.TickEvent;
import net.minecraftforge.event.entity.EntityJoinLevelEvent;
import net.minecraftforge.event.entity.EntityLeaveLevelEvent;
import net.minecraftforge.event.server.ServerStoppedEvent;
import net.minecraftforge.eventbus.api.EventPriority;
import net.minecraftforge.eventbus.api.SubscribeEvent;
import net.minecraftforge.fml.common.Mod;
import org.jetbrains.annotations.Nullable;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;

// 只认已加载的，查询永远不加载区块；聚集体能被移动魔杖挪走，每 RECHECK_INTERVAL 刻核一遍所在区块，变了就重排
// 登记、撤掉跟着各世界的 tick 走，几个世界可能同时在做，登记表用并发表；重排只在每刻末做
// 查询读不可变快照（volatile 引用，整份重建后换掉），世界生成的工作线程上问也不会出错；重建一次只让一条线程做
@Mod.EventBusSubscriber(modid = EssentialCraft5.MODID)
public final class MRUPresenceIndex {

    public static final int RECHECK_INTERVAL = 20;

    private record Where(ResourceKey<Level> dimension, long chunk) {
    }

    // 实体按编号比：服务端的实体编号不重复，和按对象比是一回事
    private static final Map<MRUPresenceEntity, Where> TRACKED = new ConcurrentHashMap<>();
    // 所有线程都读：整份不可变，换引用发布
    private static volatile Map<ResourceKey<Level>, Long2ObjectOpenHashMap<MRUPresenceEntity[]>> snapshot = Map.of();
    private static volatile boolean dirty;
    private static int recheckTimer;

    private MRUPresenceIndex() {
    }

    public static boolean usable(MRUPresenceEntity presence, int minMru, boolean skipStabilized) {
        return presence.isAlive() && !presence.isRemoved() && presence.getMRU() >= minMru && !(skipStabilized && presence.isStabilized());
    }

    public static List<MRUPresenceEntity> within(Level level, Vec3 center, double radius, int minMru, boolean skipStabilized) {
        List<MRUPresenceEntity> found = new ArrayList<>();
        Long2ObjectOpenHashMap<MRUPresenceEntity[]> chunks = chunks(level);
        if (chunks == null || chunks.isEmpty() || !(radius >= 0D)) {
            return found;
        }
        double radiusSq = radius * radius;
        int minX = ((int) Math.floor(center.x - radius)) >> 4;
        int maxX = ((int) Math.floor(center.x + radius)) >> 4;
        int minZ = ((int) Math.floor(center.z - radius)) >> 4;
        int maxZ = ((int) Math.floor(center.z + radius)) >> 4;
        for (int cx = minX; cx <= maxX; cx++) {
            for (int cz = minZ; cz <= maxZ; cz++) {
                MRUPresenceEntity[] here = chunks.get(ChunkPos.asLong(cx, cz));
                if (here == null) {
                    continue;
                }
                for (MRUPresenceEntity presence : here) {
                    if (presence.level() == level && presence.distanceToSqr(center) <= radiusSq && usable(presence, minMru, skipStabilized)) {
                        found.add(presence);
                    }
                }
            }
        }
        found.sort(Comparator.comparingDouble(presence -> presence.distanceToSqr(center)));
        return found;
    }

    @Nullable
    public static MRUPresenceEntity nearest(Level level, Vec3 center, double radius, int minMru, boolean skipStabilized) {
        List<MRUPresenceEntity> found = within(level, center, radius, minMru, skipStabilized);
        return found.isEmpty() ? null : found.get(0);
    }

    public static int count(Level level, Vec3 center, double radius, int minMru, boolean skipStabilized) {
        return within(level, center, radius, minMru, skipStabilized).size();
    }

    public static int size(Level level) {
        Long2ObjectOpenHashMap<MRUPresenceEntity[]> chunks = chunks(level);
        if (chunks == null) {
            return 0;
        }
        int total = 0;
        for (MRUPresenceEntity[] here : chunks.values()) {
            total += here.length;
        }
        return total;
    }

    @Nullable
    private static Long2ObjectOpenHashMap<MRUPresenceEntity[]> chunks(Level level) {
        if (level.isClientSide()) {
            return null;
        }
        if (dirty && level instanceof ServerLevel server && server.getServer().isSameThread()) {
            rebuild();
        }
        return snapshot.get(level.dimension());
    }

    // 最低优先级、不收已取消的：别的模组拦下不让进世界的不登记
    @SubscribeEvent(priority = EventPriority.LOWEST)
    public static void mruIndexJoin(EntityJoinLevelEvent event) {
        if (event.getEntity() instanceof MRUPresenceEntity presence && !event.getLevel().isClientSide()) {
            TRACKED.put(presence, where(presence));
            dirty = true;
        }
    }

    @SubscribeEvent
    public static void mruIndexLeave(EntityLeaveLevelEvent event) {
        if (event.getEntity() instanceof MRUPresenceEntity presence && !event.getLevel().isClientSide() && TRACKED.remove(presence) != null) {
            dirty = true;
        }
    }

    @SubscribeEvent
    public static void mruIndexTick(TickEvent.ServerTickEvent event) {
        if (event.phase != TickEvent.Phase.END) {
            return;
        }
        if (!TRACKED.isEmpty() && ++recheckTimer >= RECHECK_INTERVAL) {
            recheckTimer = 0;
            var iterator = TRACKED.entrySet().iterator();
            while (iterator.hasNext()) {
                Map.Entry<MRUPresenceEntity, Where> entry = iterator.next();
                MRUPresenceEntity presence = entry.getKey();
                if (presence.isRemoved() || !presence.isAddedToWorld()) {
                    iterator.remove();
                    dirty = true;
                    continue;
                }
                Where now = where(presence);
                if (!now.equals(entry.getValue())) {
                    entry.setValue(now);
                    dirty = true;
                }
            }
        }
        if (dirty) {
            rebuild();
        }
    }

    @SubscribeEvent
    public static void mruIndexStopped(ServerStoppedEvent event) {
        TRACKED.clear();
        snapshot = Map.of();
        dirty = false;
        recheckTimer = 0;
    }

    private static Where where(Entity entity) {
        return new Where(entity.level().dimension(), ChunkPos.asLong(entity.getBlockX() >> 4, entity.getBlockZ() >> 4));
    }

    private static synchronized void rebuild() {
        if (!dirty) {
            return;
        }
        // 先清标记再读表：读的途中又有登记、撤掉的，标记会被重新立起来，下一次再建
        dirty = false;
        Map<ResourceKey<Level>, Map<Long, List<MRUPresenceEntity>>> grouped = new HashMap<>();
        for (Map.Entry<MRUPresenceEntity, Where> entry : TRACKED.entrySet()) {
            Where where = entry.getValue();
            grouped.computeIfAbsent(where.dimension(), d -> new HashMap<>())
                    .computeIfAbsent(where.chunk(), c -> new ArrayList<>(1))
                    .add(entry.getKey());
        }
        Map<ResourceKey<Level>, Long2ObjectOpenHashMap<MRUPresenceEntity[]>> built = new HashMap<>();
        grouped.forEach((dimension, chunks) -> {
            Long2ObjectOpenHashMap<MRUPresenceEntity[]> map = new Long2ObjectOpenHashMap<>(chunks.size());
            chunks.forEach((chunk, list) -> map.put(chunk.longValue(), list.toArray(new MRUPresenceEntity[0])));
            built.put(dimension, map);
        });
        snapshot = Map.copyOf(built);
    }
}
