package com.flameforge.essentialcraft5.worldgen.hoanna;

import com.flameforge.essentialcraft5.hoanna.HoannaSearchBudget;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Holder;
import net.minecraft.core.HolderSet;
import net.minecraft.core.QuartPos;
import net.minecraft.core.registries.Registries;
import net.minecraft.resources.ResourceKey;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerChunkCache;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.level.ChunkPos;
import net.minecraft.world.level.LevelHeightAccessor;
import net.minecraft.world.level.biome.Biome;
import net.minecraft.world.level.biome.BiomeSource;
import net.minecraft.world.level.biome.Climate;
import net.minecraft.world.level.chunk.ChunkGenerator;
import net.minecraft.world.level.chunk.ChunkGeneratorStructureState;
import net.minecraft.world.level.levelgen.RandomState;
import net.minecraft.world.level.levelgen.structure.Structure;
import net.minecraft.world.level.levelgen.structure.StructureSet;
import net.minecraft.world.level.levelgen.structure.placement.RandomSpreadStructurePlacement;
import org.jetbrains.annotations.Nullable;

import java.util.ArrayList;
import java.util.List;
import java.util.Optional;
import java.util.function.BiPredicate;
import java.util.function.Predicate;

// 每一步都和世界生成用同一个判定，所以预测 = 实际（forecastMatchesTownStarts 逐个对）；几种结构混抽的集只看群系，不套结构自己的否决。
// 算噪声列的否决一列约 3 ms，每算一列就看一次表，一刻最多超出预算一列的量。
public final class StructureForecast {

    // 和城镇 findGenerationPoint 的起点一致，新结构的起点也取这里，预测才和实际对得上
    public static final int SAMPLE_OFFSET = 4;
    private static final int FINISH_CHUNK = 1024;
    private static final int CLOCK_CHUNK = 32;

    private StructureForecast() {
    }

    public record World(ChunkGeneratorStructureState state, BiomeSource biomes, Climate.Sampler sampler, int seaLevel, ChunkGenerator generator,
                        RandomState randomState, LevelHeightAccessor height) {

        public static World of(ServerLevel level) {
            ServerChunkCache cache = level.getChunkSource();
            return of(cache.getGeneratorState(), cache.getGenerator(), cache.randomState(),
                    LevelHeightAccessor.create(level.getMinBuildHeight(), level.getHeight()));
        }

        public static World of(ChunkGeneratorStructureState state, ChunkGenerator generator, RandomState randomState, LevelHeightAccessor height) {
            return new World(state, generator.getBiomeSource(), randomState.sampler(), generator.getSeaLevel(), generator, randomState, height);
        }

        public long seed() {
            return state.getLevelSeed();
        }

        public Holder<Biome> biomeAt(int blockX, int blockZ) {
            return biomes.getNoiseBiome(QuartPos.fromBlock(blockX), QuartPos.fromBlock(seaLevel), QuartPos.fromBlock(blockZ), sampler);
        }
    }

    public record Target(Holder<StructureSet> set, RandomSpreadStructurePlacement placement, Predicate<Holder<Biome>> biomes, @Nullable StartVeto veto) {

        public Target(Holder<StructureSet> set, RandomSpreadStructurePlacement placement, Predicate<Holder<Biome>> biomes) {
            this(set, placement, biomes, null);
        }

        public Target withPlacement(RandomSpreadStructurePlacement changed) {
            return new Target(set, changed, biomes, veto);
        }
    }

    public record StartVeto(BiPredicate<World, ChunkPos> rejects, boolean heavy) {
    }

    // 实现必须和自己的 findGenerationPoint 用同一个判定，否则预测和实际生成对不上
    public interface Vetoed {
        StartVeto forecastVeto();
    }

    @Nullable
    private static StartVeto vetoOf(List<Holder<Structure>> structures) {
        return structures.size() == 1 && structures.get(0).value() instanceof Vetoed vetoed ? vetoed.forecastVeto() : null;
    }

    public static List<Target> targets(World world, Holder<StructureSet> set) {
        if (!world.state().possibleStructureSets().contains(set) || !(set.value().placement() instanceof RandomSpreadStructurePlacement placement)) {
            return List.of();
        }
        List<Holder<Structure>> structures = set.value().structures().stream().map(StructureSet.StructureSelectionEntry::structure).toList();
        return List.of(new Target(set, placement, biome -> structures.stream().anyMatch(structure -> structure.value().biomes().contains(biome)),
                vetoOf(structures)));
    }

    public static List<Target> targets(ServerLevel level, ResourceKey<StructureSet> key) {
        World world = World.of(level);
        return level.registryAccess().registryOrThrow(Registries.STRUCTURE_SET).getHolder(key)
                .map(holder -> targets(world, holder)).orElse(List.of());
    }

    public static List<Target> targets(World world, HolderSet<Structure> wanted) {
        List<Target> out = new ArrayList<>();
        for (Holder<StructureSet> set : world.state().possibleStructureSets()) {
            if (!(set.value().placement() instanceof RandomSpreadStructurePlacement placement)) {
                continue;
            }
            List<Holder<Structure>> matching = set.value().structures().stream().map(StructureSet.StructureSelectionEntry::structure)
                    .filter(wanted::contains).toList();
            if (!matching.isEmpty()) {
                StartVeto veto = matching.size() == set.value().structures().size() ? vetoOf(matching) : null;
                out.add(new Target(set, placement, biome -> matching.stream().anyMatch(structure -> structure.value().biomes().contains(biome)), veto));
            }
        }
        return out;
    }

    public static int sampleX(ChunkPos chunk) {
        return chunk.getMinBlockX() + SAMPLE_OFFSET;
    }

    public static int sampleZ(ChunkPos chunk) {
        return chunk.getMinBlockZ() + SAMPLE_OFFSET;
    }

    public static BlockPos samplePoint(ChunkPos chunk, int seaLevel) {
        return new BlockPos(sampleX(chunk), seaLevel, sampleZ(chunk));
    }

    public static BlockPos resultPos(ChunkPos chunk, int seaLevel) {
        return new BlockPos(chunk.getMiddleBlockX(), seaLevel, chunk.getMiddleBlockZ());
    }

    public static ChunkPos candidate(World world, Target target, int cellX, int cellZ) {
        int spacing = target.placement().spacing();
        return target.placement().getPotentialStructureChunk(world.seed(), cellX * spacing, cellZ * spacing);
    }

    public static boolean accepts(World world, Target target, ChunkPos chunk) {
        if (!target.biomes().test(world.biomeAt(sampleX(chunk), sampleZ(chunk)))) {
            return false;
        }
        if (!target.placement().isStructureChunk(world.state(), chunk.x, chunk.z)) {
            return false;
        }
        return target.veto() == null || !target.veto().rejects().test(world, chunk);
    }

    public static boolean isPredictedStart(World world, Target target, ChunkPos chunk) {
        int spacing = target.placement().spacing();
        ChunkPos picked = candidate(world, target, Math.floorDiv(chunk.x, spacing), Math.floorDiv(chunk.z, spacing));
        return picked.equals(chunk) && accepts(world, target, chunk);
    }

    public static List<ChunkPos> predictAll(World world, Target target, ChunkPos min, ChunkPos max) {
        int spacing = target.placement().spacing();
        List<ChunkPos> out = new ArrayList<>();
        for (int cellX = Math.floorDiv(min.x, spacing); cellX <= Math.floorDiv(max.x, spacing); cellX++) {
            for (int cellZ = Math.floorDiv(min.z, spacing); cellZ <= Math.floorDiv(max.z, spacing); cellZ++) {
                ChunkPos chunk = candidate(world, target, cellX, cellZ);
                if (chunk.x < min.x || chunk.x > max.x || chunk.z < min.z || chunk.z > max.z) {
                    continue;
                }
                if (accepts(world, target, chunk)) {
                    out.add(chunk);
                }
            }
        }
        return out;
    }

    public static final class Search {

        private final World world;
        private final BlockPos center;
        private final ChunkPos centerChunk;
        private final long radiusSq;
        private final Predicate<ChunkPos> skip;
        private final List<Walker> walkers = new ArrayList<>();
        private int samples;
        private boolean done;
        private long bestDistSq = Long.MAX_VALUE;
        private BlockPos best;

        public Search(ServerLevel level, ResourceKey<StructureSet> set, BlockPos center, int radiusBlocks, Predicate<ChunkPos> skip) {
            this(World.of(level), targets(level, set), center, radiusBlocks, skip);
        }

        public Search(ServerLevel level, HolderSet<Structure> structures, BlockPos center, int radiusBlocks, Predicate<ChunkPos> skip) {
            this(World.of(level), structures, center, radiusBlocks, skip);
        }

        public Search(World world, HolderSet<Structure> structures, BlockPos center, int radiusBlocks, Predicate<ChunkPos> skip) {
            this(world, targets(world, structures), center, radiusBlocks, skip);
        }

        public Search(World world, List<Target> targets, BlockPos center, int radiusBlocks, Predicate<ChunkPos> skip) {
            this.world = world;
            this.center = center.immutable();
            this.centerChunk = new ChunkPos(center);
            long radius = Math.max(0, radiusBlocks);
            this.radiusSq = radius * radius;
            this.skip = skip;
            int radiusChunks = (int) ((radius + 15) / 16) + 1;
            for (Target target : targets) {
                walkers.add(new Walker(target, radiusChunks));
            }
            this.done = walkers.isEmpty();
        }

        public boolean step(MinecraftServer server) {
            if (done) {
                return true;
            }
            HoannaSearchBudget.Grant grant = HoannaSearchBudget.take(server);
            if (grant.empty()) {
                return false;
            }
            int before = samples;
            long started = System.nanoTime();
            boolean finished = advance(grant.points(), grant.nanos());
            HoannaSearchBudget.charge(samples - before, System.nanoTime() - started);
            return finished;
        }

        // 头一批总会走完，预算再紧每次也有进展
        public boolean advance(int maxSamples, long maxNanos) {
            if (done) {
                return true;
            }
            long started = System.nanoTime();
            int used = 0;
            int visited = 0;
            boolean heavy = false;
            while (used < maxSamples) {
                if (visited > 0 && (heavy || visited % CLOCK_CHUNK == 0) && System.nanoTime() - started >= maxNanos) {
                    return false;
                }
                Walker walker = nextWalker();
                if (walker == null) {
                    done = true;
                    return true;
                }
                visited++;
                int cost = walker.visitOne();
                used += cost;
                // 可能算过噪声列（约 3 ms）：下一格之前就看表，一刻最多超出一列的量
                heavy = cost > 0 && walker.target.veto() != null && walker.target.veto().heavy();
            }
            if (nextWalker() == null) {
                done = true;
            }
            return done;
        }

        public Search finish() {
            while (!advance(FINISH_CHUNK, Long.MAX_VALUE)) {
            }
            return this;
        }

        private Walker nextWalker() {
            Walker pick = null;
            long pickBound = Long.MAX_VALUE;
            for (Walker walker : walkers) {
                if (walker.exhausted()) {
                    continue;
                }
                long bound = walker.ringLowerBoundSq();
                if (bound > bestDistSq || bound > radiusSq) {
                    walker.stop();
                    continue;
                }
                if (pick == null || bound < pickBound) {
                    pick = walker;
                    pickBound = bound;
                }
            }
            return pick;
        }

        public boolean done() {
            return done;
        }

        public Optional<BlockPos> result() {
            return done ? Optional.ofNullable(best) : Optional.empty();
        }

        public int samples() {
            return samples;
        }

        private long distSq(ChunkPos chunk) {
            long dx = chunk.getMiddleBlockX() - center.getX();
            long dz = chunk.getMiddleBlockZ() - center.getZ();
            return dx * dx + dz * dz;
        }

        private final class Walker {

            private final Target target;
            private final int spacing;
            private final int centerCellX;
            private final int centerCellZ;
            private final int maxRing;
            private int ring;
            private int index;
            private boolean stopped;

            Walker(Target target, int radiusChunks) {
                this.target = target;
                this.spacing = target.placement().spacing();
                this.centerCellX = Math.floorDiv(centerChunk.x, spacing);
                this.centerCellZ = Math.floorDiv(centerChunk.z, spacing);
                this.maxRing = radiusChunks / spacing + 1;
            }

            boolean exhausted() {
                return stopped || ring > maxRing;
            }

            void stop() {
                stopped = true;
            }

            // 第 r 圈的区块和中心区块在某个轴上至少差 (r − 1) × spacing + 1 个区块
            long ringLowerBoundSq() {
                if (ring <= 0) {
                    return 0L;
                }
                long blocks = Math.max(0L, ((long) (ring - 1) * spacing + 1L) * 16L - 16L);
                return blocks * blocks;
            }

            int visitOne() {
                int[] cell = cellAt(ring, index);
                index++;
                if (index >= cellsInRing(ring)) {
                    ring++;
                    index = 0;
                }
                ChunkPos chunk = candidate(world, target, centerCellX + cell[0], centerCellZ + cell[1]);
                long dist = distSq(chunk);
                if (dist > radiusSq || dist >= bestDistSq || skip.test(chunk)) {
                    return 0;
                }
                samples++;
                if (accepts(world, target, chunk)) {
                    bestDistSq = dist;
                    best = resultPos(chunk, world.seaLevel());
                }
                return 1;
            }
        }
    }

    static int cellsInRing(int ring) {
        return ring == 0 ? 1 : 8 * ring;
    }

    static int[] cellAt(int ring, int i) {
        if (ring == 0) {
            return new int[]{0, 0};
        }
        int side = 2 * ring + 1;
        if (i < side) {
            return new int[]{i - ring, -ring};
        }
        i -= side;
        if (i < side) {
            return new int[]{i - ring, ring};
        }
        i -= side;
        int inner = side - 2;
        if (i < inner) {
            return new int[]{-ring, i - ring + 1};
        }
        i -= inner;
        return new int[]{ring, i - ring + 1};
    }
}
