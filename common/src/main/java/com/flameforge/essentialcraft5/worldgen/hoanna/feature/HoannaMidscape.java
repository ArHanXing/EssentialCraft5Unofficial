package com.flameforge.essentialcraft5.worldgen.hoanna.feature;

import com.flameforge.essentialcraft5.EssentialCraft5;
import com.flameforge.essentialcraft5.hoanna.Radiation;
import com.flameforge.essentialcraft5.hoanna.nest.HoannaNests;
import com.flameforge.essentialcraft5.registry.ECHoanna;
import com.flameforge.essentialcraft5.worldgen.hoanna.HoannaStructurePiece;
import com.flameforge.essentialcraft5.worldgen.hoanna.StructureRuin;
import com.flameforge.essentialcraft5.worldgen.hoanna.placement.CellSpread;
import it.unimi.dsi.fastutil.longs.LongSet;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.Holder;
import net.minecraft.core.QuartPos;
import net.minecraft.core.Registry;
import net.minecraft.core.registries.Registries;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.tags.TagKey;
import net.minecraft.util.Mth;
import net.minecraft.world.level.ChunkPos;
import net.minecraft.world.level.WorldGenLevel;
import net.minecraft.world.level.biome.Biome;
import net.minecraft.world.level.biome.BiomeSource;
import net.minecraft.world.level.biome.Climate;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.chunk.ChunkAccess;
import net.minecraft.world.level.levelgen.structure.BoundingBox;
import net.minecraft.world.level.levelgen.structure.Structure;

import javax.annotation.Nullable;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;

// 三种共用一套 cell_spread，常量要和 placed_feature/hoanna_midscape.json 一致（普查测试核对）；按区块中心的群系挑种类，和普查、结构预测同一个采样点。
// 所以跨种也两两至少隔 SEPARATION + 1 个区块；起点区块和四周 8 个区块里有城镇、宝库、前哨的引用就不放。
// 随机都按「世界种子 + 区块坐标」取格子坐标哈希，每格只看自己和同一列已有的方块，分区块放 = 一次放完。
// 离中心最远写 MAX_REACH 格，在 3 × 3 区块里，只写调用方给的 box。
public final class HoannaMidscape {

    public static final int SPACING = 14;
    public static final int SEPARATION = 7;
    public static final int SALT = 202610261;
    public static final int CRATER_MIN_BASE = 3;
    public static final int MAX_REACH = 12;
    public static final TagKey<Structure> BLOCKS_MIDSCAPE = TagKey.create(Registries.STRUCTURE, EssentialCraft5.id("blocks_midscape"));

    private static final long SEED_SALT = 0x510E527FADE682D1L;
    private static final long CAMP_SALT = 0x9B05688C2B3E6C1FL;
    private static final long FISSURE_SALT = 0x1F83D9ABFB41BD6BL;
    private static final long CRATER_SALT = 0x5BE0CD19137E2179L;

    public enum Kind {
        FROZEN_CAMP("frozen_camp"), CHAOS_FISSURE("chaos_fissure"), FALLOUT_CRATER("fallout_crater");

        private final ResourceLocation nestType;

        Kind(String name) {
            this.nestType = EssentialCraft5.id(name);
        }

        public ResourceLocation nestType() {
            return nestType;
        }
    }

    private HoannaMidscape() {
    }

    @Nullable
    public static Kind kindFor(Holder<Biome> biome, int chunkX, int chunkZ) {
        if (biome.is(ECHoanna.FROZEN_CORRUPTION)) {
            return Kind.FROZEN_CAMP;
        }
        if (biome.is(ECHoanna.CHAOS_CORRUPTION)) {
            return Kind.CHAOS_FISSURE;
        }
        if (biome.is(ECHoanna.DREADLANDS) && Radiation.chunkBase(chunkX, chunkZ) >= CRATER_MIN_BASE) {
            return Kind.FALLOUT_CRATER;
        }
        return null;
    }

    public static int centerX(ChunkPos chunk) {
        return chunk.getMinBlockX() + 8;
    }

    public static int centerZ(ChunkPos chunk) {
        return chunk.getMinBlockZ() + 8;
    }

    // 不看结构引用和地面（那些要真地形），只是候选，展示厅、排查定坐标用
    @Nullable
    public static ChunkPos nearest(long worldSeed, BiomeSource source, Climate.Sampler sampler, int seaLevel, ChunkPos from, Kind kind, int maxRing) {
        int fromCellX = Math.floorDiv(from.x, SPACING);
        int fromCellZ = Math.floorDiv(from.z, SPACING);
        int qy = QuartPos.fromBlock(seaLevel);
        ChunkPos best = null;
        long bestDistance = Long.MAX_VALUE;
        for (int ring = 0; ring <= maxRing; ring++) {
            for (int dx = -ring; dx <= ring; dx++) {
                for (int dz = -ring; dz <= ring; dz++) {
                    if (Math.max(Math.abs(dx), Math.abs(dz)) != ring) {
                        continue;
                    }
                    ChunkPos pick = CellSpread.pick(worldSeed, fromCellX + dx, fromCellZ + dz, SPACING, SEPARATION, SALT);
                    Holder<Biome> biome = source.getNoiseBiome(QuartPos.fromBlock(centerX(pick)), qy, QuartPos.fromBlock(centerZ(pick)), sampler);
                    if (kindFor(biome, pick.x, pick.z) != kind) {
                        continue;
                    }
                    long distance = (long) (pick.x - from.x) * (pick.x - from.x) + (long) (pick.z - from.z) * (pick.z - from.z);
                    if (distance < bestDistance) {
                        bestDistance = distance;
                        best = pick;
                    }
                }
            }
            // 再外一圈的格子离 from 至少 (ring) × SPACING 个区块：已经找到更近的就不用再找
            if (best != null && bestDistance <= (long) ring * SPACING * ring * SPACING) {
                return best;
            }
        }
        return best;
    }

    public static long seedFor(long worldSeed, ChunkPos chunk) {
        return HoannaStructurePiece.posHash(chunk.x, 0, chunk.z, worldSeed ^ SEED_SALT);
    }

    public static boolean isMidscapeChunk(long worldSeed, int chunkX, int chunkZ) {
        return CellSpread.isCellChunk(worldSeed, chunkX, chunkZ, SPACING, SEPARATION, SALT);
    }

    // 到 features 这一步时引用表已经算好；只读引用，四周区块就在 WorldGenRegion 里，不加载、不生成
    public static boolean blockedByStructures(WorldGenLevel level, ChunkPos chunk, int radius) {
        Registry<Structure> structures = level.registryAccess().registryOrThrow(Registries.STRUCTURE);
        for (int dx = -radius; dx <= radius; dx++) {
            for (int dz = -radius; dz <= radius; dz++) {
                ChunkAccess access = level.getChunk(chunk.x + dx, chunk.z + dz);
                for (Map.Entry<Structure, LongSet> entry : access.getAllReferences().entrySet()) {
                    if (!entry.getValue().isEmpty() && structures.wrapAsHolder(entry.getKey()).is(BLOCKS_MIDSCAPE)) {
                        return true;
                    }
                }
            }
        }
        return false;
    }

    // 不用 level.getSeaLevel()：完整世界里那是写死的 63，和生成器的不一定一样
    public static boolean place(Kind kind, WorldGenLevel level, BoundingBox box, BlockPos center, long seed, int seaLevel) {
        return switch (kind) {
            case FROZEN_CAMP -> placeCamp(level, box, center, seed);
            case CHAOS_FISSURE -> placeFissure(level, box, center, seed);
            case FALLOUT_CRATER -> placeCrater(level, box, center, seed, seaLevel);
        };
    }

    public static final float CAMP_SNOW_RADIUS = 5.5F;
    public static final int CAMP_RING_RADIUS = 8;

    public static boolean placeCamp(WorldGenLevel level, BoundingBox box, BlockPos center, long seed) {
        long salted = seed ^ CAMP_SALT;
        int cx = center.getX();
        int cy = center.getY();
        int cz = center.getZ();
        BlockPos.MutableBlockPos pos = new BlockPos.MutableBlockPos();
        int reach = (int) Math.ceil(CAMP_SNOW_RADIUS + 1F);
        for (int dx = -reach; dx <= reach; dx++) {
            for (int dz = -reach; dz <= reach; dz++) {
                int x = cx + dx;
                int z = cz + dz;
                float limit = CAMP_SNOW_RADIUS + HoannaStructurePiece.unit(HoannaStructurePiece.posHash(x, 0, z, salted));
                if (dx * dx + dz * dz > limit * limit) {
                    continue;
                }
                int ground = FeatureSupport.groundY(level, x, z, cy + 6, cy - 6);
                if (ground == Integer.MIN_VALUE) {
                    continue;
                }
                pos.set(x, ground, z);
                if (box.isInside(pos) && LeyVentFeature.isSurfaceSoil(level.getBlockState(pos))) {
                    FeatureSupport.set(level, box, pos.immutable(), Blocks.SNOW_BLOCK.defaultBlockState());
                    FeatureSupport.clearAbove(level, box, pos.immutable());
                }
            }
        }
        int spikes = 7 + FeatureSupport.intOf(HoannaStructurePiece.posHash(cx, 1, cz, salted), 3);
        float turn = HoannaStructurePiece.unit(HoannaStructurePiece.posHash(cx, 2, cz, salted)) * (float) (Math.PI * 2);
        for (int i = 0; i < spikes; i++) {
            long hash = HoannaStructurePiece.posHash(cx, 10 + i, cz, salted);
            float angle = turn + (float) (Math.PI * 2 * i / spikes) + (HoannaStructurePiece.unit(hash) - 0.5F) * 0.4F;
            int x = cx + Math.round(Mth.cos(angle) * CAMP_RING_RADIUS);
            int z = cz + Math.round(Mth.sin(angle) * CAMP_RING_RADIUS);
            // 找地面时跳过冰刺自己（分块放时别的区块可能已经把这根刺立起来了）
            int ground = FeatureSupport.groundY(level, x, z, cy + MarrowSpikeFeature.MAX_HEIGHT + 2, cy - 6, MarrowSpikeFeature::isSpikeBlock);
            if (ground == Integer.MIN_VALUE) {
                continue;
            }
            int height = i % 3 == 0 ? 6 + FeatureSupport.intOf(hash ^ 1L, 3) : 3 + FeatureSupport.intOf(hash ^ 2L, 4);
            List<BlockPos> cells = new ArrayList<>();
            MarrowSpikeFeature.placeSpike(level, box, new BlockPos(x, ground + 1, z), height, cells);
            if (HoannaStructurePiece.unit(hash ^ 3L) < 0.5F && height >= 3) {
                int dy = 1 + FeatureSupport.intOf(hash ^ 4L, height - 2);
                BlockPos marrow = new BlockPos(x, ground + 1 + dy, z);
                if (level.getBlockState(marrow).is(Blocks.PACKED_ICE)) {
                    FeatureSupport.set(level, box, marrow, HoannaFeatureBlocks.frostMarrow());
                }
            }
        }
        return placeNestCore(level, box, cx, cy, cz, Kind.FROZEN_CAMP);
    }

    public static final int FISSURE_LENGTH = 18;
    public static final int FISSURE_HALF_WIDTH = 1;
    public static final int FISSURE_DEPTH = 6;

    // 每列底下换岩浆块、不放液体；挖到的范围外扩一格有任何液体就整处不放，免得挖出口子让水、岩浆流进来
    public static boolean placeFissure(WorldGenLevel level, BoundingBox box, BlockPos center, long seed) {
        long salted = seed ^ FISSURE_SALT;
        int cx = center.getX();
        int cy = center.getY();
        int cz = center.getZ();
        boolean alongX = HoannaStructurePiece.unit(HoannaStructurePiece.posHash(cx, 1, cz, salted)) < 0.5F;
        int half = FISSURE_LENGTH / 2;
        BlockPos.MutableBlockPos pos = new BlockPos.MutableBlockPos();
        // 先查液体：地裂范围外扩一格、从最深处下一格查到 cy + 5——每列找地面从 cy + 4 往下找、从地面往下挖，
        // 最高的一列挖到 cy + 4，它头顶那格、旁边列的同一高度都要查到
        for (int t = -half - 1; t <= half; t++) {
            for (int w = -FISSURE_HALF_WIDTH - 1; w <= FISSURE_HALF_WIDTH + 1; w++) {
                for (int y = cy - FISSURE_DEPTH - 3; y <= cy + 5; y++) {
                    fissurePos(pos, cx, cz, alongX, t, w).setY(y);
                    if (!level.getFluidState(pos).isEmpty()) {
                        return false;
                    }
                }
            }
        }
        for (int t = -half; t < half; t++) {
            int index = t + half;
            int fromEnd = Math.min(index, FISSURE_LENGTH - 1 - index);
            int depth = fromEnd == 0 ? 2 : fromEnd == 1 ? 4 : FISSURE_DEPTH;
            for (int w = -FISSURE_HALF_WIDTH; w <= FISSURE_HALF_WIDTH; w++) {
                fissurePos(pos, cx, cz, alongX, t, w);
                int ground = FeatureSupport.groundY(level, pos.getX(), pos.getZ(), cy + 4, cy - 4);
                if (ground == Integer.MIN_VALUE) {
                    continue;
                }
                int x = pos.getX();
                int z = pos.getZ();
                if (!box.isInside(new BlockPos(x, ground, z))) {
                    continue;
                }
                FeatureSupport.clearAbove(level, box, new BlockPos(x, ground, z));
                for (int y = ground; y > ground - depth; y--) {
                    pos.set(x, y, z);
                    if (carvable(level, pos)) {
                        FeatureSupport.set(level, box, pos.immutable(), Blocks.AIR.defaultBlockState());
                    }
                }
                pos.set(x, ground - depth, z);
                if (carvable(level, pos)) {
                    FeatureSupport.set(level, box, pos.immutable(), Blocks.MAGMA_BLOCK.defaultBlockState());
                }
            }
        }
        int[] slots = {-7, -5, -3, -1, 1, 3, 5, 7};
        int vents = 4 + FeatureSupport.intOf(HoannaStructurePiece.posHash(cx, 2, cz, salted), 3);
        for (int i = slots.length - 1; i > 0; i--) {
            int j = FeatureSupport.intOf(HoannaStructurePiece.posHash(cx, 20 + i, cz, salted), i + 1);
            int swap = slots[i];
            slots[i] = slots[j];
            slots[j] = swap;
        }
        for (int i = 0; i < vents; i++) {
            int side = HoannaStructurePiece.unit(HoannaStructurePiece.posHash(cx, 40 + i, cz, salted)) < 0.5F ? -2 : 2;
            fissurePos(pos, cx, cz, alongX, slots[i], side);
            int ground = FeatureSupport.groundY(level, pos.getX(), pos.getZ(), cy + 4, cy - 4);
            if (ground != Integer.MIN_VALUE) {
                LeyVentFeature.placeVent(level, box, new BlockPos(pos.getX(), ground, pos.getZ()), 3, salted);
            }
        }
        int coreSide = HoannaStructurePiece.unit(HoannaStructurePiece.posHash(cx, 3, cz, salted)) < 0.5F ? -3 : 3;
        fissurePos(pos, cx, cz, alongX, 0, coreSide);
        int ground = FeatureSupport.groundY(level, pos.getX(), pos.getZ(), cy + 4, cy - 4);
        return ground != Integer.MIN_VALUE && placeNestCore(level, box, pos.getX(), ground, pos.getZ(), Kind.CHAOS_FISSURE);
    }

    private static BlockPos.MutableBlockPos fissurePos(BlockPos.MutableBlockPos pos, int cx, int cz, boolean alongX, int t, int w) {
        return alongX ? pos.set(cx + t, pos.getY(), cz + w) : pos.set(cx + w, pos.getY(), cz + t);
    }

    private static boolean carvable(WorldGenLevel level, BlockPos pos) {
        BlockState state = level.getBlockState(pos);
        return !state.isAir() && state.getFluidState().isEmpty() && state.getDestroySpeed(level, pos) >= 0F && !state.hasBlockEntity();
    }

    // 泥土类有效半径 ×0.6，地表开口约 8~11 格；最远写到 StructureRuin.craterReach，不超过 12
    public static final float CRATER_RADIUS_MIN = 14.5F;
    public static final float CRATER_RADIUS_SPAN = 1.4F;
    public static final int CRATER_DEPTH = 3;

    public static boolean placeCrater(WorldGenLevel level, BoundingBox box, BlockPos center, long seed, int seaLevel) {
        long salted = seed ^ CRATER_SALT;
        int cx = center.getX();
        int cy = center.getY();
        int cz = center.getZ();
        float radius = craterRadius(seed, cx, cz);
        int floor = Math.max(seaLevel, cy - CRATER_DEPTH);
        StructureRuin.carveCrater(level, box, new BlockPos(cx, cy + 1, cz), radius, salted, floor, StructureRuin::hardnessFactor);
        float scorch = radius * StructureRuin.K_SOFT * StructureRuin.JITTER_MIN - 0.5F;
        int reach = (int) Math.ceil(scorch);
        BlockPos.MutableBlockPos pos = new BlockPos.MutableBlockPos();
        for (int dx = -reach; dx <= reach; dx++) {
            for (int dz = -reach; dz <= reach; dz++) {
                if (dx * dx + dz * dz > scorch * scorch) {
                    continue;
                }
                int x = cx + dx;
                int z = cz + dz;
                int ground = FeatureSupport.groundY(level, x, z, cy + 3, floor - 2);
                if (ground == Integer.MIN_VALUE) {
                    continue;
                }
                pos.set(x, ground, z);
                if (box.isInside(pos) && LeyVentFeature.isSurfaceSoil(level.getBlockState(pos))) {
                    boolean coarse = FeatureSupport.intOf(HoannaStructurePiece.posHash(x, ground, z, salted ^ 1L), 3) < 2;
                    FeatureSupport.set(level, box, pos.immutable(), (coarse ? Blocks.COARSE_DIRT : Blocks.SOUL_SOIL).defaultBlockState());
                    FeatureSupport.clearAbove(level, box, pos.immutable());
                }
            }
        }
        int clusters = 3 + FeatureSupport.intOf(HoannaStructurePiece.posHash(cx, 1, cz, salted), 3);
        float turn = HoannaStructurePiece.unit(HoannaStructurePiece.posHash(cx, 2, cz, salted)) * (float) (Math.PI * 2);
        for (int i = 0; i < clusters; i++) {
            // 均分方向再抖一点：几个簇不会落在同一格
            long hash = HoannaStructurePiece.posHash(cx, 10 + i, cz, salted);
            float angle = turn + (float) (Math.PI * 2 * i / clusters) + (HoannaStructurePiece.unit(hash) - 0.5F) * 0.5F;
            float distance = 2F + 4F * HoannaStructurePiece.unit(hash ^ 1L);
            int x = cx + Math.round(Mth.cos(angle) * distance);
            int z = cz + Math.round(Mth.sin(angle) * distance);
            int ground = FeatureSupport.groundY(level, x, z, cy + 3, floor - 2);
            if (ground == Integer.MIN_VALUE) {
                continue;
            }
            BlockPos at = new BlockPos(x, ground + 1, z);
            BlockState cluster = HoannaFeatureBlocks.radiantCluster(Direction.UP);
            if (!cluster.isAir() && level.getBlockState(at).isAir() && cluster.canSurvive(level, at)) {
                FeatureSupport.set(level, box, at, cluster);
            }
        }
        int ground = FeatureSupport.groundY(level, cx, cz, cy + 3, floor - 2);
        return ground != Integer.MIN_VALUE && placeNestCore(level, box, cx, ground, cz, Kind.FALLOUT_CRATER);
    }

    public static float craterRadius(long seed, int cx, int cz) {
        return CRATER_RADIUS_MIN + CRATER_RADIUS_SPAN * HoannaStructurePiece.unit(HoannaStructurePiece.posHash(cx, 0, cz, seed ^ CRATER_SALT));
    }

    // box 外的不放，由覆盖它的那一次放
    private static boolean placeNestCore(WorldGenLevel level, BoundingBox box, int x, int ground, int z, Kind kind) {
        BlockPos at = new BlockPos(x, ground + 1, z);
        if (!box.isInside(at)) {
            return true;
        }
        if (!FeatureSupport.isClearable(level.getBlockState(at))) {
            return false;
        }
        return HoannaNests.placeCore(level, at, kind.nestType());
    }
}
