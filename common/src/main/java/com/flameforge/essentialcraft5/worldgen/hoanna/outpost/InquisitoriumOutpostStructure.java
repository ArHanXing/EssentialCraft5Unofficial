package com.flameforge.essentialcraft5.worldgen.hoanna.outpost;

import com.flameforge.essentialcraft5.worldgen.hoanna.HoannaStructurePiece;
import com.flameforge.essentialcraft5.worldgen.hoanna.StructureForecast;
import com.flameforge.essentialcraft5.worldgen.hoanna.SurfaceColumn;
import com.mojang.serialization.MapCodec;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Holder;
import net.minecraft.core.QuartPos;
import net.minecraft.util.Mth;
import net.minecraft.util.RandomSource;
import net.minecraft.world.level.ChunkPos;
import net.minecraft.world.level.biome.Biome;
import net.minecraft.world.level.levelgen.structure.BoundingBox;
import net.minecraft.world.level.levelgen.structure.Structure;
import net.minecraft.world.level.levelgen.structure.StructureType;

import java.util.ArrayList;
import java.util.List;
import java.util.Optional;

// 只挂海纳尔的群系标签：createForNormal 按群系源过滤结构集，主世界、下界、末地连判定都不做；spacing / separation 由暗影区普查定。
// 群系在起点区块最小角 +4、海平面那一点判，生成桩也放在这一点，和结构预测同一点，所以预测 = 实际；群系不对直接返回，不算地面。
// 定高只取场地中心 1 列（约 3 ms），顶上是液体就不放，结构预测照同一列否决，解码器不会指到水面上；其余地形一律不拒。
// 营地整个落在一个区块里，到它自己那个区块 postProcess 时按已有方块找地面，只有一个区块写它，没有竞态，不另算噪声列。
public class InquisitoriumOutpostStructure extends Structure implements StructureForecast.Vetoed {

    public static final MapCodec<InquisitoriumOutpostStructure> CODEC = simpleCodec(InquisitoriumOutpostStructure::new);

    public static final int ARENA_RADIUS = 18;
    public static final int CLEAR_HEIGHT = 16;
    public static final int FILL_DEPTH = 8;
    public static final int PYLON_RING = 15;
    public static final int PYLON_COUNT = 8;
    public static final int PYLON_MIN = 6;
    public static final int PYLON_MAX = 12;
    public static final int BROKEN_MIN = 2;
    public static final int BROKEN_MAX = 4;
    public static final int PYLON_SUPPORT = 32;
    public static final int DAIS_HALF = 2;
    public static final int CAMP_COUNT = 2;
    public static final int CAMP_MIN_DISTANCE = 26;
    public static final int CAMP_MAX_DISTANCE = 30;
    public static final int CAMP_HALF = 3;
    public static final int CAMP_REACH = 40;
    public static final int CAMP_TRIES = 32;
    public static final int MAX_RADIUS = 34;

    private static final long PIECE_SEED_STEP = 0x9E3779B97F4A7C15L;

    public InquisitoriumOutpostStructure(StructureSettings settings) {
        super(settings);
    }

    @Override
    public StructureType<?> type() {
        return OutpostStructures.INQUISITORIUM_OUTPOST.get();
    }

    public record PylonSpec(int x, int z, int height, boolean broken) {
    }

    public record CampSpec(int x, int z) {
    }

    public record Plan(int centerX, int centerZ, int ground, long seed, List<PylonSpec> pylons, List<CampSpec> camps) {

        public int floorY() {
            return ground - 1;
        }

        public BlockPos daisTop() {
            return new BlockPos(centerX, ground + 1, centerZ);
        }
    }

    @Override
    protected Optional<GenerationStub> findGenerationPoint(GenerationContext context) {
        if (!biomeAllows(context)) {
            return Optional.empty();
        }
        ChunkPos chunk = context.chunkPos();
        int seaLevel = context.chunkGenerator().getSeaLevel();
        SurfaceColumn column = SurfaceColumn.of(context, centerX(chunk), centerZ(chunk));
        if (column.liquidTop()) {
            return Optional.empty();
        }
        int ground = Math.max(seaLevel, column.floor());
        Plan plan = plan(context.random(), chunk, ground);
        BlockPos stub = new BlockPos(StructureForecast.sampleX(chunk), ground, StructureForecast.sampleZ(chunk));
        return Optional.of(new GenerationStub(stub, builder -> createPieces(plan).forEach(builder::addPiece)));
    }

    @Override
    public StructureForecast.StartVeto forecastVeto() {
        return new StructureForecast.StartVeto((world, chunk) -> SurfaceColumn.sample(world.generator(), centerX(chunk), centerZ(chunk), world.height(),
                world.randomState()).liquidTop(), true);
    }

    public static boolean biomeAllows(GenerationContext context) {
        ChunkPos chunk = context.chunkPos();
        int y = context.chunkGenerator().getSeaLevel();
        Holder<Biome> biome = context.chunkGenerator().getBiomeSource().getNoiseBiome(QuartPos.fromBlock(StructureForecast.sampleX(chunk)), QuartPos.fromBlock(y),
                QuartPos.fromBlock(StructureForecast.sampleZ(chunk)), context.randomState().sampler());
        return context.validBiome().test(biome);
    }

    public static int centerX(ChunkPos chunk) {
        return chunk.getMiddleBlockX();
    }

    public static int centerZ(ChunkPos chunk) {
        return chunk.getMiddleBlockZ();
    }

    public static Plan plan(RandomSource random, ChunkPos chunk, int ground) {
        long seed = random.nextLong();
        int cx = centerX(chunk);
        int cz = centerZ(chunk);
        float base = random.nextFloat() * Mth.TWO_PI;
        int brokenCount = 2 + random.nextInt(2);
        boolean[] broken = new boolean[PYLON_COUNT];
        for (int picked = 0; picked < brokenCount; ) {
            int index = random.nextInt(PYLON_COUNT);
            if (!broken[index]) {
                broken[index] = true;
                picked++;
            }
        }
        List<PylonSpec> pylons = new ArrayList<>(PYLON_COUNT);
        for (int i = 0; i < PYLON_COUNT; i++) {
            float angle = base + i * Mth.TWO_PI / PYLON_COUNT;
            // 2 × 2 的中心在 (cx + 0.5 + cos·R, cz + 0.5 + sin·R) 附近：最小角取它减一
            int x = Mth.floor(cx + 0.5F + Mth.cos(angle) * PYLON_RING) - 1;
            int z = Mth.floor(cz + 0.5F + Mth.sin(angle) * PYLON_RING) - 1;
            int height = broken[i] ? BROKEN_MIN + random.nextInt(BROKEN_MAX - BROKEN_MIN + 1) : PYLON_MIN + random.nextInt(PYLON_MAX - PYLON_MIN + 1);
            pylons.add(new PylonSpec(x, z, height, broken[i]));
        }
        float campBase = random.nextFloat() * Mth.TWO_PI;
        List<CampSpec> camps = new ArrayList<>(CAMP_COUNT);
        for (int k = 0; k < CAMP_COUNT; k++) {
            float aim = campBase + k * Mth.PI;
            CampSpec camp = null;
            CampSpec last = null;
            for (int attempt = 0; attempt < CAMP_TRIES && camp == null; attempt++) {
                float angle = aim + (random.nextFloat() - 0.5F) * 1.0F;
                float distance = CAMP_MIN_DISTANCE + random.nextFloat() * (CAMP_MAX_DISTANCE - CAMP_MIN_DISTANCE);
                int x = Mth.floor(cx + 0.5F + Mth.cos(angle) * distance);
                int z = Mth.floor(cz + 0.5F + Mth.sin(angle) * distance);
                last = new CampSpec(x, z);
                double d = Math.sqrt((double) (x - cx) * (x - cx) + (double) (z - cz) * (z - cz));
                if (campFitsChunk(x, z) && d >= CAMP_MIN_DISTANCE && d <= CAMP_MAX_DISTANCE) {
                    camp = last;
                }
            }
            camps.add(camp != null ? camp : intoChunk(last));
        }
        return new Plan(cx, cz, ground, seed, List.copyOf(pylons), List.copyOf(camps));
    }

    public static boolean campFitsChunk(int x, int z) {
        int lx = x & 15;
        int lz = z & 15;
        return lx >= CAMP_HALF && lx <= 15 - CAMP_HALF && lz >= CAMP_HALF && lz <= 15 - CAMP_HALF;
    }

    private static CampSpec intoChunk(CampSpec camp) {
        int x = (camp.x() & ~15) + Mth.clamp(camp.x() & 15, CAMP_HALF, 15 - CAMP_HALF);
        int z = (camp.z() & ~15) + Mth.clamp(camp.z() & 15, CAMP_HALF, 15 - CAMP_HALF);
        return new CampSpec(x, z);
    }

    // 顺序不能乱：同一区块里按这个顺序 postProcess，先削平、铺地板，再立柱子
    public static List<HoannaStructurePiece> createPieces(Plan plan) {
        int floor = plan.floorY();
        int cx = plan.centerX();
        int cz = plan.centerZ();
        List<HoannaStructurePiece> pieces = new ArrayList<>();
        int index = 0;
        OutpostPieces.Arena arena = new OutpostPieces.Arena(0, new BoundingBox(cx - ARENA_RADIUS, floor - FILL_DEPTH, cz - ARENA_RADIUS,
                cx + ARENA_RADIUS, floor + CLEAR_HEIGHT, cz + ARENA_RADIUS), pieceSeed(plan.seed(), index++));
        arena.setGroundY(plan.ground());
        pieces.add(arena);
        OutpostPieces.Dais dais = new OutpostPieces.Dais(1, new BoundingBox(cx - DAIS_HALF, floor, cz - DAIS_HALF, cx + DAIS_HALF, floor + 1, cz + DAIS_HALF),
                pieceSeed(plan.seed(), index++));
        dais.setGroundY(plan.ground());
        pieces.add(dais);
        for (PylonSpec spec : plan.pylons()) {
            OutpostPieces.Pylon pylon = new OutpostPieces.Pylon(1, new BoundingBox(spec.x(), floor - PYLON_SUPPORT, spec.z(), spec.x() + 1,
                    floor + spec.height() + 1, spec.z() + 1), pieceSeed(plan.seed(), index++), spec.height(), spec.broken());
            pylon.setGroundY(plan.ground());
            pieces.add(pylon);
        }
        for (CampSpec spec : plan.camps()) {
            OutpostPieces.Camp camp = new OutpostPieces.Camp(1, new BoundingBox(spec.x() - CAMP_HALF, floor - CAMP_REACH, spec.z() - CAMP_HALF,
                    spec.x() + CAMP_HALF, floor + CAMP_REACH, spec.z() + CAMP_HALF), pieceSeed(plan.seed(), index++));
            camp.setGroundY(plan.ground());
            pieces.add(camp);
        }
        return pieces;
    }

    public static long pieceSeed(long seed, int index) {
        return HoannaStructurePiece.mix(seed + (index + 1L) * PIECE_SEED_STEP);
    }
}
