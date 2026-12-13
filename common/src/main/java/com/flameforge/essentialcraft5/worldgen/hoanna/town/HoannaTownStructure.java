package com.flameforge.essentialcraft5.worldgen.hoanna.town;

import com.flameforge.essentialcraft5.worldgen.hoanna.HoannaStructurePiece;
import com.flameforge.essentialcraft5.worldgen.hoanna.StructureForecast;
import com.flameforge.essentialcraft5.worldgen.hoanna.StructureRuin;
import com.mojang.serialization.MapCodec;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Holder;
import net.minecraft.core.QuartPos;
import net.minecraft.util.RandomSource;
import net.minecraft.world.level.ChunkPos;
import net.minecraft.world.level.biome.Biome;
import net.minecraft.world.level.levelgen.Heightmap;
import net.minecraft.world.level.levelgen.LegacyRandomSource;
import net.minecraft.world.level.levelgen.WorldgenRandom;
import net.minecraft.world.level.levelgen.structure.BoundingBox;
import net.minecraft.world.level.levelgen.structure.Structure;
import net.minecraft.world.level.levelgen.structure.StructureType;
import net.minecraft.world.level.levelgen.structure.pieces.StructurePiecesBuilder;

import java.util.ArrayList;
import java.util.List;
import java.util.Optional;
import java.util.function.IntBinaryOperator;

// 不用 beard（terrain_adaptation none）：城镇 7 × 7 区块都要多算一遍噪声。原作不查群系、海上也生成，这里只挂海纳尔 6 个陆地群系。
// 定高放在拼件回调里：1.20.1 跨区块的件由并行的生成线程各自 postProcess，照原作在 addComponentParts 里算有竞态，塔会断成两截。
// 每件只取包围盒中心 1 列，一列约 3 ms；/locate、探索类指南针、主线程同步要 FULL 区块时都在主线程上等这段，别再往定高里加列。
// 同一座城镇缓存列高也没用，各件的中心几乎不会落在同一列上。弹坑只挖当前区块，结果和区块生成顺序无关。
public class HoannaTownStructure extends Structure implements StructureForecast.Vetoed {

    public static final MapCodec<HoannaTownStructure> CODEC = simpleCodec(HoannaTownStructure::new);

    public static final float EXPLOSION_RADIUS = 15F;
    public static final int MAX_HOUSE_CRATERS = 3;
    public static final int ROAD_HALF_HEIGHT = 3;

    private static final long PIECE_SEED_STEP = 0x9E3779B97F4A7C15L;
    private static final long HOUSE_CRATER_SALT = 0xA54FF53A5F1D36F1L;

    public HoannaTownStructure(StructureSettings settings) {
        super(settings);
    }

    @Override
    public StructureType<?> type() {
        return TownStructures.HOANNA_TOWN.get();
    }

    public record Plan(long townSeed, HoannaTownPieces.Layout layout) {
    }

    // findGenerationPoint 和 GameTest 共用；随机是 setLargeFeatureSeed(种子, 区块 x, 区块 z)，同一区块、同一世界种子算出来一样
    public static Plan plan(RandomSource random, ChunkPos chunk) {
        long townSeed = random.nextLong();
        HoannaTownPieces.Layout layout = HoannaTownPieces.layout(random, chunk.getMinBlockX() + 2, chunk.getMinBlockZ() + 2);
        return new Plan(townSeed, layout);
    }

    // 和 findGenerationPoint 抽到的是同一个布局：那边在布局之前只取了地面列和群系，没动随机。纯计算，不取噪声列
    @Override
    public StructureForecast.StartVeto forecastVeto() {
        return new StructureForecast.StartVeto((world, chunk) -> !plan(largeFeatureRandom(world.seed(), chunk), chunk).layout().isValid(), false);
    }

    // 要和 Structure.GenerationContext 里的 makeRandom 一致
    public static WorldgenRandom largeFeatureRandom(long seed, ChunkPos chunk) {
        WorldgenRandom random = new WorldgenRandom(new LegacyRandomSource(0L));
        random.setLargeFeatureSeed(seed, chunk.x, chunk.z);
        return random;
    }

    @Override
    protected Optional<GenerationStub> findGenerationPoint(GenerationContext context) {
        ChunkPos chunk = context.chunkPos();
        int seaLevel = context.chunkGenerator().getSeaLevel();
        int centerX = chunk.getMinBlockX() + 4;
        int centerZ = chunk.getMinBlockZ() + 4;
        int startGround = columnGround(context, centerX, centerZ, seaLevel);
        // 群系先判：海上的格子不布局、不定高，/locate 逐格试的时候省事
        Holder<Biome> biome = context.chunkGenerator().getBiomeSource().getNoiseBiome(QuartPos.fromBlock(centerX), QuartPos.fromBlock(startGround),
                QuartPos.fromBlock(centerZ), context.randomState().sampler());
        if (!context.validBiome().test(biome)) {
            return Optional.empty();
        }
        Plan plan = plan(context.random(), chunk);
        if (!plan.layout().isValid()) {
            return Optional.empty();
        }
        return Optional.of(new GenerationStub(new BlockPos(centerX, startGround, centerZ),
                builder -> createPieces(context, plan, startGround).forEach(builder::addPiece)));
    }

    // 拼件顺序同原作 components，同一区块里按这个顺序 postProcess；每件定高只取 1 列噪声，见类注释
    public static List<HoannaStructurePiece> createPieces(GenerationContext context, Plan plan, int startGround) {
        int seaLevel = context.chunkGenerator().getSeaLevel();
        return createPieces(plan, startGround, (x, z) -> columnGround(context, x, z, seaLevel));
    }

    // GameTest 传计数的假地面，守着每件只取中心 1 列
    public static List<HoannaStructurePiece> createPieces(Plan plan, int startGround, IntBinaryOperator groundAt) {
        List<HoannaStructurePiece> pieces = new ArrayList<>();
        List<HoannaStructurePiece> craters = new ArrayList<>();
        int index = 0;
        for (HoannaTownPieces.Planned planned : plan.layout().pieces()) {
            long seed = pieceSeed(plan.townSeed(), index++);
            BoundingBox box = planned.box();
            switch (planned.kind()) {
                case START -> pieces.add(onGround(new HoannaTownPieces.Start(planned.depth(),
                        vertical(box, startGround - ROAD_HALF_HEIGHT, startGround + ROAD_HALF_HEIGHT), planned.facing(), seed), startGround));
                case ROAD -> pieces.add(onGround(new HoannaTownPieces.Road(planned.depth(),
                        vertical(box, startGround - ROAD_HALF_HEIGHT, startGround + ROAD_HALF_HEIGHT), planned.facing(), seed), startGround));
                case TOWER -> {
                    int ground = pieceGround(box, groundAt);
                    pieces.add(onGround(new HoannaTownPieces.Tower(planned.depth(),
                            vertical(box, ground, ground + HoannaTownPieces.TOWER_HEIGHT - 1), planned.facing(), seed), ground));
                }
                case HOUSE -> {
                    int ground = pieceGround(box, groundAt);
                    int bottom = ground - HoannaTownPieces.HOUSE_FLOOR_Y;
                    HoannaTownPieces.House house = new HoannaTownPieces.House(planned.depth(),
                            vertical(box, bottom, bottom + HoannaTownPieces.House.height(planned.floors()) - 1), planned.facing(), seed,
                            planned.floors(), planned.radius());
                    pieces.add(onGround(house, ground));
                    craters.addAll(houseCraters(house, ground));
                }
                case SPREADER -> {
                    int ground = pieceGround(box, groundAt);
                    pieces.add(onGround(new HoannaTownPieces.Spreader(planned.depth(), vertical(box, ground - 1, ground + 6), planned.facing(), seed),
                            ground));
                }
                case TORCH -> {
                    int ground = pieceGround(box, groundAt);
                    pieces.add(onGround(new HoannaTownPieces.Torch(planned.depth(), vertical(box, ground, ground + 3), planned.facing(), seed), ground));
                }
                case EXPLOSION -> {
                    int ground = pieceGround(box, groundAt);
                    BlockPos center = new BlockPos(box.minX() + 2, ground, box.minZ() + 2);
                    craters.add(onGround(new HoannaTownPieces.Crater(planned.depth(), center, EXPLOSION_RADIUS, seed), ground));
                }
            }
        }
        pieces.addAll(craters);
        return pieces;
    }

    // min(3, F) 个，楼层 i 在 [⌈F/2⌉, F] 里随机、半径 3 + i/3，同原作。
    // 随机只由房子的种子决定，不占结构生成随机。
    public static List<HoannaTownPieces.Crater> houseCraters(HoannaTownPieces.House house, int ground) {
        int floors = house.floors();
        int count = Math.min(MAX_HOUSE_CRATERS, floors);
        int lowest = (floors + 1) / 2;
        int side = house.radius() * 2 + 1;
        int floorY = houseCraterFloor(ground);
        BoundingBox box = house.getBoundingBox();
        RandomSource random = RandomSource.create(HoannaStructurePiece.mix(house.seed() ^ HOUSE_CRATER_SALT));
        List<HoannaTownPieces.Crater> craters = new ArrayList<>(count);
        for (int k = 0; k < count; k++) {
            int storey = lowest + random.nextInt(floors - lowest + 1);
            BlockPos center = new BlockPos(box.minX() + random.nextInt(side), ground + storey * HoannaTownPieces.STOREY_HEIGHT + random.nextInt(5),
                    box.minZ() + random.nextInt(side));
            HoannaTownPieces.Crater crater = new HoannaTownPieces.Crater(house.getGenDepth(), center, houseCraterRadius(storey), random.nextLong(), floorY);
            crater.setGroundY(ground);
            craters.add(crater);
        }
        return craters;
    }

    // 二楼楼板在地面 + 5；一楼天花板在地面 + 4，不挖
    public static int houseCraterFloor(int ground) {
        return ground + HoannaTownPieces.STOREY_HEIGHT;
    }

    // 同原作，整数除
    public static float houseCraterRadius(int storey) {
        return 3 + storey / 3;
    }

    public static long pieceSeed(long townSeed, int index) {
        return HoannaStructurePiece.mix(townSeed + (index + 1L) * PIECE_SEED_STEP);
    }

    // 只取 1 列，原因见类注释；不用框架的 averageGroundY，它取 5 列，/locate 和探索类指南针会卡主线程约 0.2 秒
    public static int pieceGround(BoundingBox box, IntBinaryOperator groundAt) {
        BlockPos center = box.getCenter();
        return groundAt.applyAsInt(center.getX(), center.getZ());
    }

    // 每次调用算一列噪声，约 3 ms，只在生成阶段调
    public static int columnGround(GenerationContext context, int x, int z, int seaLevel) {
        return Math.max(seaLevel, HoannaStructurePiece.groundYAt(context, x, z, Heightmap.Types.OCEAN_FLOOR_WG));
    }

    private static BoundingBox vertical(BoundingBox box, int minY, int maxY) {
        return new BoundingBox(box.minX(), minY, box.minZ(), box.maxX(), maxY, box.maxZ());
    }

    private static <P extends HoannaStructurePiece> P onGround(P piece, int ground) {
        piece.setGroundY(ground);
        return piece;
    }
}
