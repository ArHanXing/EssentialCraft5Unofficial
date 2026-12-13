package com.flameforge.essentialcraft5.entity.mob;

import com.flameforge.essentialcraft5.EssentialCraft5;
import com.flameforge.essentialcraft5.registry.ECNetherEndMobs;
import com.flameforge.essentialcraft5.registry.ECNetherEndMobs.Config.StalkerValues;
import com.flameforge.essentialcraft5.util.ECLevels;
import net.minecraft.core.BlockPos;
import net.minecraft.resources.ResourceKey;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.util.RandomSource;
import net.minecraft.world.Difficulty;
import net.minecraft.world.entity.EntitySelector;
import net.minecraft.world.entity.MobCategory;
import net.minecraft.world.entity.MobSpawnType;
import net.minecraft.world.entity.SpawnPlacements;
import net.minecraft.world.level.GameRules;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.NaturalSpawner;
import net.minecraft.world.level.biome.Biomes;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.levelgen.Heightmap;
import net.minecraftforge.common.util.FakePlayer;
import net.minecraftforge.event.ForgeEventFactory;
import net.minecraftforge.event.TickEvent;
import net.minecraftforge.event.server.ServerStoppedEvent;
import net.minecraftforge.eventbus.api.SubscribeEvent;
import net.minecraftforge.fml.common.Mod;
import org.jetbrains.annotations.Nullable;

import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.function.Predicate;

// 潜行者不进群系刷怪表：末地外岛的表里只有末影人（权重 10），潜行者进表的话权重 1 就占约 9% 的刷怪尝试，末影人农场会受影响。
// 照原版幻翼、巡逻队的写法按玩家判，刷的时候照样过 SpawnPlacements、PositionCheck 和 onFinalizeSpawn，被取消的不留任何东西。
@Mod.EventBusSubscriber(modid = EssentialCraft5.MODID)
public final class VoidStalkerSpawner {

    public static final int SPOT_TRIES = 8;
    public static final int NEARBY_RADIUS = 64;
    /** 原版 {@code NaturalSpawner.MAGIC_NUMBER}（17 × 17，包级可见，这里照抄） */
    public static final int MOB_CAP_CHUNKS = 289;

    public enum Outcome {
        SPAWNED,
        OFF,
        NOT_ELIGIBLE,
        PEACEFUL,
        NO_ROLL,
        MONSTER_CAP,
        NO_SPOT,
        CROWDED,
        BLOCKED
    }

    private static final Map<ResourceKey<Level>, Integer> COUNTDOWN = new HashMap<>();

    @Nullable
    private static ServerLevel testLevel;
    @Nullable
    private static Predicate<BlockPos> testOuter;
    @Nullable
    private static Boolean testMonsterCap;
    @Nullable
    private static Difficulty testDifficulty;

    private VoidStalkerSpawner() {
    }

    @SubscribeEvent
    public static void onVoidStalkerLevelTick(TickEvent.LevelTickEvent event) {
        if (event.phase != TickEvent.Phase.END || !(event.level instanceof ServerLevel level) || level.dimension() != Level.END) {
            return;
        }
        StalkerValues cfg = ECNetherEndMobs.Config.stalker();
        if (cfg.spawnChance() <= 0D || cfg.spawnMaxNearby() <= 0) {
            return;
        }
        int left = COUNTDOWN.getOrDefault(level.dimension(), -1);
        if (left < 0) {
            // 第一次：随机错开，免得每次开服都在同一刻掷
            left = 1 + level.random.nextInt(Math.max(1, cfg.spawnInterval()));
        }
        if (--left > 0) {
            COUNTDOWN.put(level.dimension(), left);
            return;
        }
        COUNTDOWN.put(level.dimension(), cfg.spawnInterval());
        if (!level.getGameRules().getBoolean(GameRules.RULE_DOMOBSPAWNING) || !level.getServer().isSpawningMonsters()) {
            return;
        }
        for (ServerPlayer player : List.copyOf(level.players())) {
            trySpawnFor(player, level.random, true);
        }
    }

    @SubscribeEvent
    public static void onVoidStalkerServerStopped(ServerStoppedEvent event) {
        COUNTDOWN.clear();
    }

    public static Outcome trySpawnFor(ServerPlayer player, RandomSource random, boolean roll) {
        StalkerValues cfg = ECNetherEndMobs.Config.stalker();
        if (cfg.spawnChance() <= 0D || cfg.spawnMaxNearby() <= 0) {
            return Outcome.OFF;
        }
        if (!(player.level() instanceof ServerLevel level) || !eligible(player)) {
            return Outcome.NOT_ELIGIBLE;
        }
        if (difficulty(level) == Difficulty.PEACEFUL) {
            return Outcome.PEACEFUL;
        }
        if (roll && random.nextDouble() >= cfg.spawnChance()) {
            return Outcome.NO_ROLL;
        }
        if (monsterCapReached(level)) {
            return Outcome.MONSTER_CAP;
        }
        BlockPos spot = findSpot(level, player.blockPosition(), random, cfg);
        if (spot == null) {
            return Outcome.NO_SPOT;
        }
        if (MobSpawnRules.countExact(level, ECNetherEndMobs.VOID_STALKER.get(), spot, NEARBY_RADIUS) >= cfg.spawnMaxNearby()) {
            return Outcome.CROWDED;
        }
        return spawnAt(level, spot, random) != null ? Outcome.SPAWNED : Outcome.BLOCKED;
    }

    public static boolean eligible(ServerPlayer player) {
        return player.isAlive() && !player.isSpectator() && !player.isCreative() && !(player instanceof FakePlayer)
                && player.level() instanceof ServerLevel level && isOuterEnd(level, player.blockPosition());
    }

    public static boolean isOuterEnd(ServerLevel level, BlockPos pos) {
        if (level == testLevel && testOuter != null) {
            return testOuter.test(pos);
        }
        return level.dimension() == Level.END && !level.getBiome(pos).is(Biomes.THE_END);
    }

    public static boolean monsterCapReached(ServerLevel level) {
        Boolean override = level == testLevel ? testMonsterCap : null;
        if (override != null) {
            return override;
        }
        NaturalSpawner.SpawnState state = level.getChunkSource().getLastSpawnState();
        return state != null && capReached(state.getMobCategoryCounts().getInt(MobCategory.MONSTER), state.getSpawnableChunkCount());
    }

    /** 原版每维度怪物上限：70 × 可刷区块数 / 289（{@code NaturalSpawner.SpawnState.canSpawnForCategory}） */
    public static boolean capReached(int monsters, int spawnableChunks) {
        return monsters >= MobCategory.MONSTER.getMaxInstancesPerChunk() * spawnableChunks / MOB_CAP_CHUNKS;
    }

    @Nullable
    public static BlockPos findSpot(ServerLevel level, BlockPos center, RandomSource random, StalkerValues cfg) {
        int near = Math.min(cfg.spawnMin(), cfg.spawnMax());
        int far = Math.max(cfg.spawnMin(), cfg.spawnMax());
        for (int i = 0; i < SPOT_TRIES; i++) {
            double angle = random.nextDouble() * Math.PI * 2D;
            double dist = near + random.nextDouble() * (far - near);
            int x = (int) Math.floor(center.getX() + 0.5D + Math.cos(angle) * dist);
            int z = (int) Math.floor(center.getZ() + 0.5D + Math.sin(angle) * dist);
            BlockPos column = new BlockPos(x, center.getY(), z);
            if (!level.isInWorldBounds(column) || !ECLevels.isFullyLoaded(level, column)) {
                continue;
            }
            int y = level.getHeight(Heightmap.Types.MOTION_BLOCKING, x, z);
            if (y <= level.getMinBuildHeight()) {
                continue;
            }
            BlockPos feet = new BlockPos(x, y, z);
            if (!level.getBlockState(feet.below()).is(Blocks.END_STONE) || !level.isInWorldBounds(feet)
                    || !level.getWorldBorder().isWithinBounds(feet) || !isOuterEnd(level, feet) || !level.isPositionEntityTicking(feet)) {
                continue;
            }
            if (level.getNearestPlayer(x + 0.5D, y, z + 0.5D, near, EntitySelector.NO_SPECTATORS) != null) {
                continue;
            }
            return feet;
        }
        return null;
    }

    @Nullable
    public static VoidStalkerEntity spawnAt(ServerLevel level, BlockPos feet, RandomSource random) {
        if (!SpawnPlacements.checkSpawnRules(ECNetherEndMobs.VOID_STALKER.get(), level, MobSpawnType.NATURAL, feet, random)) {
            return null;
        }
        VoidStalkerEntity stalker = ECNetherEndMobs.VOID_STALKER.get().create(level);
        if (stalker == null) {
            return null;
        }
        stalker.moveTo(feet.getX() + 0.5D, feet.getY(), feet.getZ() + 0.5D, random.nextFloat() * 360F, 0F);
        if (!ForgeEventFactory.checkSpawnPosition(stalker, level, MobSpawnType.NATURAL)) {
            return null;
        }
        ForgeEventFactory.onFinalizeSpawn(stalker, level, level.getCurrentDifficultyAt(feet), MobSpawnType.NATURAL, null, null);
        if (stalker.isSpawnCancelled() || !level.addFreshEntity(stalker)) {
            return null;
        }
        return stalker;
    }

    private static Difficulty difficulty(ServerLevel level) {
        Difficulty override = level == testLevel ? testDifficulty : null;
        return override != null ? override : level.getDifficulty();
    }

    // 在同一段同步代码里设、测、置回（全传 null）
    public static void setTestOverrides(@Nullable ServerLevel level, @Nullable Predicate<BlockPos> outer, @Nullable Boolean monsterCap,
                                        @Nullable Difficulty difficulty) {
        testLevel = level;
        testOuter = outer;
        testMonsterCap = monsterCap;
        testDifficulty = difficulty;
    }
}
