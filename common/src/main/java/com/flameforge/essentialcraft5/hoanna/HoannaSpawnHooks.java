package com.flameforge.essentialcraft5.hoanna;

import com.flameforge.essentialcraft5.EssentialCraft5;
import com.flameforge.essentialcraft5.entity.mob.ECMonster;
import com.flameforge.essentialcraft5.entity.mob.MobSpawnRules;
import com.flameforge.essentialcraft5.hoanna.event.HoannaEvent;
import com.flameforge.essentialcraft5.hoanna.event.HoannaEvents;
import com.flameforge.essentialcraft5.registry.ECHoanna;
import com.flameforge.essentialcraft5.registry.ECHoannaNativesA;
import com.flameforge.essentialcraft5.registry.ECHoannaNativesC;
import com.flameforge.essentialcraft5.registry.ECHoannaNativesC.Config.SpawnValues;
import com.flameforge.essentialcraft5.registry.ECTags;
import it.unimi.dsi.fastutil.longs.LongSet;
import net.minecraft.core.BlockPos;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.Mob;
import net.minecraft.world.entity.MobCategory;
import net.minecraft.world.level.StructureManager;
import net.minecraft.world.level.biome.MobSpawnSettings;
import net.minecraft.world.level.levelgen.structure.Structure;
import net.minecraft.world.level.levelgen.structure.StructureSpawnOverride;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.event.level.LevelEvent;
import net.neoforged.neoforge.event.server.ServerStoppedEvent;
import net.neoforged.bus.api.SubscribeEvent;
import org.jetbrains.annotations.Nullable;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.IdentityHashMap;
import java.util.List;
import java.util.Map;

// 基础刷怪表是群系 JSON（服主可以用数据包覆盖），这里只做跟着潮汐和天灾变的部分。
// 换出来的条目必须是固定的实例：canSpawnMobAt 刷每一只前会再发一次这个事件，用 List.contains 按引用比对，所以缩放副本按（原条目, 倍数）缓存。
// 先缩放原有的本地怪、再追加天灾条目，追加的不跟着潮汐缩放；落在结构自带的怪物刷怪覆盖里时不追加，不让巡卫、棱晶混进墓穴。
// 毒雾条目是 FumeSpawns 在同一个事件里另加的，不在本地怪标签里，这里不碰。只在服务端主线程用。
@EventBusSubscriber(modid = EssentialCraft5.MODID)
public final class HoannaSpawnHooks {

    // 和巡卫在黑暗天灾时的刷怪判定、棱晶自己的附近上限共用 MobSpawnRules 的缓存，半径要一致
    public static final int CALAMITY_RADIUS = 64;
    public static final int PATROLLER_MIN_GROUP = 2;
    public static final int PATROLLER_MAX_GROUP = 3;
    public static final int PRISM_MIN_GROUP = 1;
    public static final int PRISM_MAX_GROUP = 2;
    static final int MAX_CACHED = 1024;

    private static final Map<MobSpawnSettings.SpawnerData, Map<Long, MobSpawnSettings.SpawnerData>> SCALED = new IdentityHashMap<>();
    @Nullable
    private static MobSpawnSettings.SpawnerData darknessPatroller;
    @Nullable
    private static MobSpawnSettings.SpawnerData stormPrism;
    // 测试世界是超平坦的原版群系，靠它当成陆地或海；null 为按真实群系
    @Nullable
    private static volatile Boolean testLand;
    @Nullable
    private static volatile Boolean testOverride;

    private HoannaSpawnHooks() {
    }

    @SubscribeEvent
    public static void hoannaSpawnHooksPotentialSpawns(LevelEvent.PotentialSpawns event) {
        if (event.getMobCategory() != MobCategory.MONSTER || !(event.getLevel() instanceof ServerLevel level) || !ECHoanna.isHoanna(level)) {
            return;
        }
        apply(event, level, event.getPos());
    }

    public static void apply(LevelEvent.PotentialSpawns event, ServerLevel level, BlockPos pos) {
        SpawnValues cfg = ECHoannaNativesC.Config.spawns();
        HoannaEvent calamity = HoannaEvents.current(level);
        double tide = tideFactor(level, cfg);
        double scavenger = calamity == HoannaEvent.FUMES ? cfg.fumesScavengerMultiplier() : 1D;
        // 潮位 0.5（或关掉 tide_weights）、又没有毒雾时本地怪一条都不用换：不复制刷怪表、不逐条判标签。
        // 这个事件在怪物没到上限时每个可刷区块每刻都可能发好几次（getRandomSpawnMobAt 一次 + 每次尝试的 canSpawnMobAt 一次）
        if (tide != 1D || scavenger != 1D) {
            for (MobSpawnSettings.SpawnerData data : new ArrayList<>(event.getSpawnerDataList())) {
                if (!data.type.is(ECTags.HOANNA_NATIVES)) {
                    continue;
                }
                double factor = data.type == ECHoannaNativesA.HOANNA_SCAVENGER.get() ? tide * scavenger : tide;
                if (factor == 1D) {
                    continue;
                }
                event.removeSpawnerData(data);
                if (factor > 0D) {
                    event.addSpawnerData(scaled(data, factor));
                }
                // 倍数 0（毒雾倍数填 0）就是这一条整个去掉：缩放副本的权重至少是 1，换进去等于没关掉
            }
        }
        // 结构覆盖放在最后判：只在天灾里、条件都满足时才查（原版取刷怪表时刚查过同一格，结构起点已在缓存里）
        if (calamity == HoannaEvent.DARKNESS && cfg.darknessPatrollerWeight() > 0 && isLand(level, pos)
                && MobSpawnRules.nearbyCount(level, ECHoannaNativesC.INQUISITORIUM_PATROLLER.get(), pos, CALAMITY_RADIUS) < cfg.darknessPatrollerMaxNearby()
                && !inMonsterOverride(level, pos)) {
            event.addSpawnerData(darknessPatroller(cfg.darknessPatrollerWeight()));
        }
        if (calamity == HoannaEvent.LEY_STORM && cfg.stormPrismWeight() > 0 && isLand(level, pos)
                && MobSpawnRules.nearbyCount(level, ECHoannaNativesA.MANA_PRISM.get(), pos, CALAMITY_RADIUS) < cfg.stormPrismMaxNearby()
                && !inMonsterOverride(level, pos)) {
            event.addSpawnerData(stormPrism(cfg.stormPrismWeight()));
        }
    }

    public static double tideFactor(ServerLevel level, SpawnValues cfg) {
        return cfg.tideWeights() ? 0.75D + 0.5D * HoannaTide.value(level) : 1D;
    }

    // 同一个原条目、同一个倍数必须是同一个实例，canSpawnMobAt 按引用比对
    public static MobSpawnSettings.SpawnerData scaled(MobSpawnSettings.SpawnerData data, double factor) {
        if (SCALED.size() >= MAX_CACHED && !SCALED.containsKey(data)) {
            // 群系表里的条目是固定的几十个；别的模组每次新建条目塞进来才会涨到这里，清掉重来（清的那一刻最多让一次刷怪落空）
            SCALED.clear();
        }
        Map<Long, MobSpawnSettings.SpawnerData> byFactor = SCALED.computeIfAbsent(data, d -> new HashMap<>(8));
        return byFactor.computeIfAbsent(Double.doubleToLongBits(factor), bits -> new MobSpawnSettings.SpawnerData(data.type,
                scaledWeight(data.getWeight().asInt(), factor), data.minCount, data.maxCount));
    }

    // 至少 1：权重 0 的条目原版会报错
    public static int scaledWeight(int weight, double factor) {
        return (int) Math.max(1L, Math.round(weight * factor));
    }

    public static MobSpawnSettings.SpawnerData darknessPatroller(int weight) {
        MobSpawnSettings.SpawnerData data = darknessPatroller;
        if (data == null || data.getWeight().asInt() != weight) {
            data = new MobSpawnSettings.SpawnerData(ECHoannaNativesC.INQUISITORIUM_PATROLLER.get(), weight, PATROLLER_MIN_GROUP, PATROLLER_MAX_GROUP);
            darknessPatroller = data;
        }
        return data;
    }

    public static MobSpawnSettings.SpawnerData stormPrism(int weight) {
        MobSpawnSettings.SpawnerData data = stormPrism;
        if (data == null || data.getWeight().asInt() != weight) {
            data = new MobSpawnSettings.SpawnerData(ECHoannaNativesA.MANA_PRISM.get(), weight, PRISM_MIN_GROUP, PRISM_MAX_GROUP);
            stormPrism = data;
        }
        return data;
    }

    // 调用时那一格所在区块已经加载
    public static boolean isLand(ServerLevel level, BlockPos pos) {
        Boolean test = testLand;
        if (test != null) {
            return test;
        }
        return level.getBiome(pos).is(ECHoanna.HOANNA_LAND);
    }

    // 判法照原版 ChunkGenerator.getMobsAt：结构有 MONSTER 覆盖时原版用结构的表，不用群系表
    public static boolean inMonsterOverride(ServerLevel level, BlockPos pos) {
        Boolean test = testOverride;
        if (test != null) {
            return test;
        }
        StructureManager structures = level.structureManager();
        for (Map.Entry<Structure, LongSet> entry : structures.getAllStructuresAt(pos).entrySet()) {
            StructureSpawnOverride override = entry.getKey().spawnOverrides().get(MobCategory.MONSTER);
            if (override == null) {
                continue;
            }
            boolean piece = override.boundingBox() == StructureSpawnOverride.BoundingBoxType.PIECE;
            boolean[] inside = {false};
            structures.fillStartsForStructure(entry.getKey(), entry.getValue(), start -> {
                if (!inside[0] && (piece ? structures.structureHasPieceAt(pos, start) : start.getBoundingBox().isInside(pos))) {
                    inside[0] = true;
                }
            });
            if (inside[0]) {
                return true;
            }
        }
        return false;
    }

    public static boolean darknessActive(ServerLevel level) {
        return HoannaEvents.isActive(level, HoannaEvent.DARKNESS);
    }

    public static double eliteChanceMultiplier(Mob mob) {
        if (!(mob.level() instanceof ServerLevel level) || !ECHoanna.isHoanna(level) || HoannaEvents.current(level).isNone()) {
            return 1D;
        }
        return ECHoannaNativesC.Config.spawns().calamityEliteMultiplier();
    }

    public static void setTestLand(@Nullable Boolean land) {
        testLand = land;
    }

    public static void setTestStructureOverride(@Nullable Boolean inside) {
        testOverride = inside;
    }

    public static int cachedEntries() {
        return SCALED.size();
    }

    public static boolean isNative(EntityType<?> type) {
        return type.is(ECTags.HOANNA_NATIVES);
    }

    @SubscribeEvent
    public static void hoannaSpawnHooksServerStopped(ServerStoppedEvent event) {
        SCALED.clear();
        darknessPatroller = null;
        stormPrism = null;
    }
}
