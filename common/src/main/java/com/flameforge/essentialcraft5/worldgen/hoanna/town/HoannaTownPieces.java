package com.flameforge.essentialcraft5.worldgen.hoanna.town;

import com.flameforge.essentialcraft5.EssentialCraft5;
import com.flameforge.essentialcraft5.loot.HoannaLoot;
import com.flameforge.essentialcraft5.registry.ECAlloys;
import com.flameforge.essentialcraft5.registry.ECEssence;
import com.flameforge.essentialcraft5.registry.ECMaterials;
import com.flameforge.essentialcraft5.worldgen.hoanna.HoannaStructureBlocks;
import com.flameforge.essentialcraft5.worldgen.hoanna.HoannaStructurePiece;
import com.flameforge.essentialcraft5.worldgen.hoanna.StructureRuin;
import net.minecraft.core.BlockPos;
import net.minecraft.resources.ResourceKey;
import net.minecraft.core.Direction;
import net.minecraft.core.SectionPos;
import net.minecraft.core.registries.Registries;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.Tag;
import net.minecraft.tags.TagKey;
import net.minecraft.util.RandomSource;
import net.minecraft.world.level.ChunkPos;
import net.minecraft.world.level.StructureManager;
import net.minecraft.world.level.WorldGenLevel;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.BushBlock;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.chunk.ChunkAccess;
import net.minecraft.world.level.chunk.ChunkGenerator;
import net.minecraft.world.level.chunk.LevelChunk;
import net.minecraft.world.level.levelgen.Heightmap;
import net.minecraft.world.level.levelgen.structure.BoundingBox;
import net.minecraft.world.level.levelgen.structure.pieces.StructurePieceSerializationContext;
import net.minecraft.world.level.levelgen.structure.pieces.StructurePieceType;

import java.util.ArrayList;
import java.util.Collections;
import java.util.List;

/**
 * 城镇废墟的布局与 7 种拼件。原作 {@code StructureTownPieces}（924 行）+ {@code MapGenTown}。
 * <p>
 * <b>两段</b>：
 * <ol>
 *   <li>{@link #layout}：照原作只算包围盒（y 统一是布局高度 64~78，只用来判相交——所有件在 y 74~78 都重叠，相交实际是平面上的）。
 *       件种、权重、上限、道路长度、两侧房子的间隔、随机数的抽法全照原作，所以件数、塔数、城镇大小和原作一样（模拟 {@code tools/gen/hoanna/town_sim.py}：
 *       约 23 件、塔 3.2 座、道路 ≤ 8 条、离中心最远 54 格）。纯函数，GameTest 直接拿 500 个种子跑。</li>
 *   <li>{@link HoannaTownStructure} 把布局变成真的拼件：逐件定高（生成阶段按噪声算，不在 postProcess 里算），末尾追加弹坑件。</li>
 * </ol>
 * <p>
 * <b>原作 bug 照原作保留</b>：道路两端分叉时，朝西、朝东的路往北 / 往南分出去的新路方向写反了
 * （原作 L544 / L550 / L562 / L568，和原版 1.12 {@code VillagePieces.Path} 比对过：原版是 WEST → NORTH / SOUTH，EC 写成 SOUTH / NORTH），
 * 新路的包围盒压在自己身上、永远放不下。结果是只有朝北、朝南的路能分叉，城镇实际约 23 件、7 × 7 区块。
 * 修掉的话城镇会长到约 470 件、半径约 300 格（设 64 格上限也有约 76 件、塔的箱子是原作的 2.6 倍）——这个 bug 决定了原作城镇的大小，修掉等于换一个结构。
 * 见 {@link Planner#branchRoads}。
 * <p>
 * <b>方块</b>：强化石、强化玻璃、魔力护板、魔力栅栏、强化石栅栏、魔力光源直接用注册字段；虚空石、虚空栅栏、混凝土、悬浮器、散射器是 ECVoid 的，
 * 一律经 {@link HoannaStructureBlocks} 按注册名取（没注册时退回石头 / 空气，模块副本里照样能生成）。
 * <p>
 * <b>跨区块确定</b>：拼件里所有「这一格放不放、放什么」的随机都按世界坐标取哈希（{@link HoannaStructurePiece#localUnit}、{@link StructureRuin}），
 * 不用 postProcess 按区块播种的 random（那个只给箱子的战利品种子用）；只读自己这一列的方块。一个件跨几个区块、哪个区块先生成，结果都一样。
 */
public final class HoannaTownPieces {

    /** 安全网：离起点中心超过这么多格的件不放（原作最远 54 格，模拟 2000 座从没到过；保证整座城镇落在起点 ±8 区块的引用范围里） */
    public static final int TOWN_MAX_RADIUS = 64;
    // 原作 Intersection 的布局高度 y 64~78
    public static final int LAYOUT_Y = 64;
    // 原作 generateAndAddComponent 的件深度上限
    public static final int MAX_PIECE_DEPTH = 500;
    // 原作 generateAndAddRoadPiece 的深度上限 50 + terrainType，terrainType 恒为 0
    public static final int MAX_ROAD_DEPTH = 50;
    // 原作的 ±600 格限制
    public static final int LEGACY_REACH = 600;
    public static final int TOWER_HEIGHT = 64;
    public static final int STOREY_HEIGHT = 5;
    // y 0 是四角悬浮器那一行，埋在地面里
    public static final int HOUSE_FLOOR_Y = 1;
    public static final int ROAD_COVER_SKIP = 3;

    static final long DEBRIS_SALT = 0x3C6EF372FE94F82BL;

    private HoannaTownPieces() {
    }

    /** 布局里的件种（{@link #HOUSE} 是原作 House1~4 合一，用 radius 区分） */
    public enum Kind {
        START,
        ROAD,
        TOWER,
        HOUSE,
        SPREADER,
        TORCH,
        EXPLOSION
    }

    // 房子半径照原作 House1 5、House2 4、House3 3、House4 7，边长 2r + 1；实际盖 F + 1 层
    public record Planned(Kind kind, int minX, int minY, int minZ, int maxX, int maxY, int maxZ, Direction facing, int depth, int floors,
                          int radius) {

        static Planned of(Kind kind, BoundingBox box, Direction facing, int depth, int floors, int radius) {
            return new Planned(kind, box.minX(), box.minY(), box.minZ(), box.maxX(), box.maxY(), box.maxZ(), facing, depth, floors, radius);
        }

        public BoundingBox box() {
            return new BoundingBox(minX, minY, minZ, maxX, maxY, maxZ);
        }

        public int xSpan() {
            return maxX - minX + 1;
        }

        public int zSpan() {
            return maxZ - minZ + 1;
        }

        boolean intersects(BoundingBox other) {
            return maxX >= other.minX() && minX <= other.maxX() && maxZ >= other.minZ() && minZ <= other.maxZ()
                    && maxY >= other.minY() && minY <= other.maxY();
        }
    }

    public record Layout(int originX, int originZ, List<Planned> pieces) {

        public int centerX() {
            return originX + 2;
        }

        public int centerZ() {
            return originZ + 2;
        }

        public int count(Kind kind) {
            int n = 0;
            for (Planned piece : pieces) {
                if (piece.kind() == kind) {
                    n++;
                }
            }
            return n;
        }

        public int nonRoadCount() {
            return pieces.size() - count(Kind.ROAD);
        }

        public boolean isValid() {
            return nonRoadCount() > 2;
        }

        public int extent() {
            int max = 0;
            for (Planned piece : pieces) {
                max = Math.max(max, Math.max(Math.max(Math.abs(piece.minX() - centerX()), Math.abs(piece.maxX() - centerX())),
                        Math.max(Math.abs(piece.minZ() - centerZ()), Math.abs(piece.maxZ() - centerZ()))));
            }
            return max;
        }
    }

    public static Layout layout(RandomSource random, int x, int z) {
        return new Planner(random, x, z).run();
    }

    // 顺序就是原作的抽签顺序，不能调
    private enum Template {
        HOUSE4(Kind.HOUSE, 4, 30, 7, 3),
        TOWER(Kind.TOWER, 20, 10, 0, 0),
        HOUSE1(Kind.HOUSE, 20, 30, 5, 2),
        EXPLOSION(Kind.EXPLOSION, 3, 100, 0, 0),
        SPREADER(Kind.SPREADER, 15, 60, 0, 0),
        HOUSE2(Kind.HOUSE, 15, 30, 4, 5),
        HOUSE3(Kind.HOUSE, 8, 30, 3, 9);

        final Kind kind;
        final int weight;
        final int limit;
        final int radius;
        final int floorRoll;

        Template(Kind kind, int weight, int limit, int radius, int floorRoll) {
            this.kind = kind;
            this.weight = weight;
            this.limit = limit;
            this.radius = radius;
            this.floorRoll = floorRoll;
        }
    }

    private static final class Weight {
        final Template template;
        int spawned;

        Weight(Template template) {
            this.template = template;
        }

        boolean canSpawnMore() {
            return spawned < template.limit;
        }
    }

    private static final class Planner {
        private final RandomSource random;
        private final List<Planned> all = new ArrayList<>();
        private final List<Planned> pendingRoads = new ArrayList<>();
        private final List<Planned> pendingHouses = new ArrayList<>();
        private final List<Weight> weights = new ArrayList<>();
        private final int originX;
        private final int originZ;
        private final int centerX;
        private final int centerZ;
        private Weight last;

        Planner(RandomSource random, int x, int z) {
            this.random = random;
            this.originX = x;
            this.originZ = z;
            this.centerX = x + 2;
            this.centerZ = z + 2;
            for (Template template : Template.values()) {
                weights.add(new Weight(template));
            }
        }

        Layout run() {
            // 朝向随机只为照原作消耗一次随机，后面抽出来的数才和原作一致
            Direction facing = Direction.from2DDataValue(random.nextInt(4));
            BoundingBox startBox = new BoundingBox(originX, LAYOUT_Y, originZ, originX + 5, LAYOUT_Y + 14, originZ + 5);
            Planned start = Planned.of(Kind.START, startBox, facing, 0, 0, 0);
            all.add(start);
            int roadY = startBox.maxY() - 4;
            addRoad(startBox.minX() - 1, roadY, startBox.minZ() + 1, Direction.WEST, 0);
            addRoad(startBox.maxX() + 1, roadY, startBox.minZ() + 1, Direction.EAST, 0);
            addRoad(startBox.minX() + 1, roadY, startBox.minZ() - 1, Direction.NORTH, 0);
            addRoad(startBox.minX() + 1, roadY, startBox.maxZ() + 1, Direction.SOUTH, 0);
            // 先把路展开完，再随机取走待处理的房子：房子没有子件，取只为照原作消耗随机
            while (!pendingRoads.isEmpty() || !pendingHouses.isEmpty()) {
                if (pendingRoads.isEmpty()) {
                    pendingHouses.remove(random.nextInt(pendingHouses.size()));
                } else {
                    buildRoad(pendingRoads.remove(random.nextInt(pendingRoads.size())));
                }
            }
            return new Layout(originX, originZ, Collections.unmodifiableList(new ArrayList<>(all)));
        }

        private void buildRoad(Planned road) {
            int length = Math.max(road.xSpan(), road.zSpan());
            boolean placed = false;
            for (int i = random.nextInt(18); i < length - 8; i += 2 + random.nextInt(18)) {
                Planned piece = nextNN(road, i);
                if (piece != null) {
                    i += Math.max(piece.xSpan(), piece.zSpan());
                    placed = true;
                }
            }
            for (int i = random.nextInt(18); i < length - 8; i += 2 + random.nextInt(18)) {
                Planned piece = nextPP(road, i);
                if (piece != null) {
                    i += Math.max(piece.xSpan(), piece.zSpan());
                    placed = true;
                }
            }
            branchRoads(road, placed);
        }

        /**
         * 原作 L538~572：路的两端各有 17/18 的机会分出一条新路。
         * <p>
         * <b>照原作保留的 bug</b>：朝西、朝东的路，第一条本该往北（NORTH）、第二条本该往南（SOUTH），原作写反了
         * （L544 / L550 写 SOUTH、L562 / L568 写 NORTH）。新路从这条路的北边沿（minZ − 1）起却朝南长，包围盒压在这条路自己身上，
         * 永远放不下（反之亦然）——所以东西向的路从不分叉，城镇只有约 23 件。这个 bug 决定了原作城镇的实际大小（修掉约 470 件），
         * 定了照原作不修，别「顺手修」。原版 1.12 {@code VillagePieces.Path} 的写法是 WEST / EAST → NORTH、SOUTH。
         */
        private void branchRoads(Planned road, boolean placed) {
            if (placed && random.nextInt(18) > 0) {
                switch (road.facing()) {
                    case SOUTH -> addRoad(road.minX() - 1, road.minY(), road.maxZ() - 2, Direction.WEST, road.depth());
                    case WEST -> addRoad(road.minX(), road.minY(), road.minZ() - 1, Direction.SOUTH, road.depth()); // 原作写反（应为 NORTH），照原作
                    case NORTH -> addRoad(road.minX() - 1, road.minY(), road.minZ(), Direction.WEST, road.depth());
                    case EAST -> addRoad(road.maxX() - 2, road.minY(), road.minZ() - 1, Direction.SOUTH, road.depth()); // 原作写反（应为 NORTH），照原作
                    default -> {
                    }
                }
            }
            if (placed && random.nextInt(18) > 0) {
                switch (road.facing()) {
                    case SOUTH -> addRoad(road.maxX() + 1, road.minY(), road.maxZ() - 2, Direction.EAST, road.depth());
                    case WEST -> addRoad(road.minX(), road.minY(), road.maxZ() + 1, Direction.NORTH, road.depth()); // 原作写反（应为 SOUTH），照原作
                    case NORTH -> addRoad(road.maxX() + 1, road.minY(), road.minZ(), Direction.EAST, road.depth());
                    case EAST -> addRoad(road.maxX() - 2, road.minY(), road.maxZ() + 1, Direction.NORTH, road.depth()); // 原作写反（应为 SOUTH），照原作
                    default -> {
                    }
                }
            }
        }

        private Planned nextNN(Planned road, int offset) {
            return switch (road.facing()) {
                case SOUTH, NORTH -> addPiece(road.minX() - 1, road.minY(), road.minZ() + offset, Direction.WEST, road.depth());
                case WEST, EAST -> addPiece(road.minX() + offset, road.minY(), road.minZ() - 1, Direction.NORTH, road.depth());
                default -> null;
            };
        }

        private Planned nextPP(Planned road, int offset) {
            return switch (road.facing()) {
                case SOUTH, NORTH -> addPiece(road.maxX() + 1, road.minY(), road.minZ() + offset, Direction.EAST, road.depth());
                case WEST, EAST -> addPiece(road.minX() + offset, road.minY(), road.maxZ() + 1, Direction.SOUTH, road.depth());
                default -> null;
            };
        }

        private Planned addPiece(int x, int y, int z, Direction facing, int depth) {
            if (depth > MAX_PIECE_DEPTH || Math.abs(x - originX) > LEGACY_REACH || Math.abs(z - originZ) > LEGACY_REACH) {
                return null;
            }
            Planned piece = choosePiece(x, y, z, facing, depth + 1);
            if (piece != null) {
                all.add(piece);
                pendingHouses.add(piece);
            }
            return piece;
        }

        private Planned addRoad(int x, int y, int z, Direction facing, int depth) {
            if (depth > MAX_ROAD_DEPTH || Math.abs(x - originX) > LEGACY_REACH || Math.abs(z - originZ) > LEGACY_REACH) {
                return null;
            }
            BoundingBox box = null;
            for (int length = 7 * (random.nextInt(3) + 3); length >= 7; length -= 7) {
                BoundingBox candidate = BoundingBox.orientBox(x, y, z, 0, 0, 0, 5, 5, length, facing);
                if (fits(candidate)) {
                    box = candidate;
                    break;
                }
            }
            if (box != null && box.minY() > 10) {
                // 原作 Path 的深度直接取父件的 index，所以路的深度恒为 0
                Planned road = Planned.of(Kind.ROAD, box, facing, depth, 0, 0);
                all.add(road);
                pendingRoads.add(road);
                return road;
            }
            return null;
        }

        // 抽中的放不下就接着试表里后面的件种：原作的 for 循环没有 break，照原作
        private Planned choosePiece(int x, int y, int z, Direction facing, int depth) {
            int total = totalWeight();
            if (total <= 0) {
                return null;
            }
            for (int attempt = 0; attempt < 5; attempt++) {
                int roll = random.nextInt(total);
                for (Weight weight : weights) {
                    roll -= weight.template.weight;
                    if (roll < 0) {
                        if (!weight.canSpawnMore() || weight == last && weights.size() > 1) {
                            break;
                        }
                        Planned piece = create(weight.template, x, y, z, facing, depth);
                        if (piece != null) {
                            weight.spawned++;
                            last = weight;
                            if (!weight.canSpawnMore()) {
                                weights.remove(weight);
                            }
                            return piece;
                        }
                    }
                }
            }
            BoundingBox torch = BoundingBox.orientBox(x, y, z, 0, 0, 0, 3, 4, 3, facing);
            return fits(torch) ? Planned.of(Kind.TORCH, torch, facing, depth, 0, 0) : null;
        }

        private int totalWeight() {
            boolean any = false;
            int total = 0;
            for (Weight weight : weights) {
                if (weight.canSpawnMore()) {
                    any = true;
                }
                total += weight.template.weight;
            }
            return any ? total : -1;
        }

        // 房子先抽层数再判相交，照原作的随机顺序；House4 不查 canTownGoDeeper，同原作
        private Planned create(Template template, int x, int y, int z, Direction facing, int depth) {
            switch (template) {
                case TOWER -> {
                    BoundingBox box = BoundingBox.orientBox(x, y, z, 0, 0, 0, 9, TOWER_HEIGHT, 9, facing);
                    return box.minY() > 10 && fits(box) ? Planned.of(Kind.TOWER, box, facing, depth, 0, 0) : null;
                }
                case EXPLOSION -> {
                    BoundingBox box = BoundingBox.orientBox(x, y, z, 0, 0, 0, 5, 5, 5, facing);
                    return box.minY() > 10 && fits(box) ? Planned.of(Kind.EXPLOSION, box, facing, depth, 0, 0) : null;
                }
                case SPREADER -> {
                    BoundingBox box = BoundingBox.orientBox(x, y, z, 0, 0, 0, 3, 7, 3, facing);
                    return box.minY() > 10 && fits(box) ? Planned.of(Kind.SPREADER, box, facing, depth, 0, 0) : null;
                }
                default -> {
                    int floors = random.nextInt(template.floorRoll) + 1;
                    int side = template.radius * 2 + 1;
                    BoundingBox box = BoundingBox.orientBox(x, y, z, 0, 0, 0, side, floors * STOREY_HEIGHT + 1, side, facing);
                    boolean deepEnough = template == Template.HOUSE4 || box.minY() > 10;
                    return deepEnough && fits(box) ? Planned.of(Kind.HOUSE, box, facing, depth, floors, template.radius) : null;
                }
            }
        }

        private boolean fits(BoundingBox box) {
            if (Math.max(Math.abs(box.minX() - centerX), Math.abs(box.maxX() - centerX)) > TOWN_MAX_RADIUS
                    || Math.max(Math.abs(box.minZ() - centerZ), Math.abs(box.maxZ() - centerZ)) > TOWN_MAX_RADIUS) {
                return false;
            }
            for (Planned piece : all) {
                if (piece.intersects(box)) {
                    return false;
                }
            }
            return true;
        }
    }

    abstract static class TownPiece extends HoannaStructurePiece {

        TownPiece(StructurePieceType type, int genDepth, BoundingBox box, Direction facing,
                  long seed) {
            super(type, genDepth, box, seed);
            setOrientation(facing);
        }

        TownPiece(StructurePieceType type, CompoundTag tag) {
            super(type, tag);
        }
    }

    public static final class Start extends TownPiece {

        public Start(int genDepth, BoundingBox box, Direction facing, long seed) {
            super(TownStructures.TOWN_START.get(), genDepth, box, facing, seed);
        }

        public Start(CompoundTag tag) {
            super(TownStructures.TOWN_START.get(), tag);
        }

        @Override
        public void postProcess(WorldGenLevel level, StructureManager structureManager, ChunkGenerator generator, RandomSource random,
                                BoundingBox chunkBox, ChunkPos chunkPos, BlockPos pivot) {
        }
    }

    // 原作只看 y 62~63 两格，高于海平面的地方没有路，这里跟着地形铺。
    // 包围盒高度只是起点地面 ±3，路面可能在包围盒上下，照样铺：postProcess 的 chunkBox 是整个区块的高度。
    public static final class Road extends TownPiece {
        // 放在内层类：外层的布局不碰注册表，没启动游戏也能单独跑布局统计
        public static final TagKey<Block> REPLACEABLE = TagKey.create(Registries.BLOCK, EssentialCraft5.id("town_road_replaceable"));

        public Road(int genDepth, BoundingBox box, Direction facing, long seed) {
            super(TownStructures.TOWN_ROAD.get(), genDepth, box, facing, seed);
        }

        public Road(CompoundTag tag) {
            super(TownStructures.TOWN_ROAD.get(), tag);
        }

        @Override
        public void postProcess(WorldGenLevel level, StructureManager structureManager, ChunkGenerator generator, RandomSource random,
                                BoundingBox chunkBox, ChunkPos chunkPos, BlockPos pivot) {
            BlockState concrete = HoannaStructureBlocks.concrete();
            int minX = Math.max(boundingBox.minX(), chunkBox.minX());
            int maxX = Math.min(boundingBox.maxX(), chunkBox.maxX());
            int minZ = Math.max(boundingBox.minZ(), chunkBox.minZ());
            int maxZ = Math.min(boundingBox.maxZ(), chunkBox.maxZ());
            BlockPos.MutableBlockPos pos = new BlockPos.MutableBlockPos();
            for (int x = minX; x <= maxX; x++) {
                for (int z = minZ; z <= maxZ; z++) {
                    paveColumn(level, chunkBox, pos, x, z, concrete);
                }
            }
        }

        private static void paveColumn(WorldGenLevel level, BoundingBox chunkBox, BlockPos.MutableBlockPos pos, int x, int z, BlockState concrete) {
            int top = surfaceTop(level, x, z);
            int bottom = Math.max(level.getMinBuildHeight(), top - ROAD_COVER_SKIP);
            int y = top;
            BlockState state = level.getBlockState(pos.set(x, y, z));
            while (y > bottom && isLooseCover(state)) {
                y--;
                state = level.getBlockState(pos.set(x, y, z));
            }
            if (!chunkBox.isInside(pos) || !(state.is(Blocks.WATER) || state.is(REPLACEABLE))) {
                return;
            }
            level.setBlock(pos, concrete, Block.UPDATE_CLIENTS);
            for (int above = y + 1; above <= top; above++) {
                if (chunkBox.isInside(pos.set(x, above, z))) {
                    level.setBlock(pos, Blocks.AIR.defaultBlockState(), Block.UPDATE_CLIENTS);
                }
            }
        }

        // 花（1.20 的 FlowerBlock 不带 replaceable）、蘑菇、树苗都是 BushBlock，单靠 canBeReplaced() 会漏掉
        private static boolean isLooseCover(BlockState state) {
            return !state.isAir() && state.getFluidState().isEmpty() && (state.canBeReplaced() || state.getBlock() instanceof BushBlock);
        }
    }

    // 完整区块没有 WG 高度图，改用同样判据的 WORLD_SURFACE，免得现建高度图、在开发环境里报「Unprimed heightmap」
    static int surfaceTop(WorldGenLevel level, int x, int z) {
        ChunkAccess chunk = level.getChunk(SectionPos.blockToSectionCoord(x), SectionPos.blockToSectionCoord(z));
        Heightmap.Types type = chunk instanceof LevelChunk ? Heightmap.Types.WORLD_SURFACE : Heightmap.Types.WORLD_SURFACE_WG;
        return chunk.getHeight(type, x, z);
    }

    // 原作把角柱往下补的 (7, 0) 写成了 (8, 0)，那一角少一根柱子、地面不平时悬空；这里改成 (7, 0)，纯外观。
    public static final class Tower extends TownPiece {

        public Tower(int genDepth, BoundingBox box, Direction facing, long seed) {
            super(TownStructures.TOWN_TOWER.get(), genDepth, box, facing, seed);
        }

        public Tower(CompoundTag tag) {
            super(TownStructures.TOWN_TOWER.get(), tag);
        }

        @Override
        public void postProcess(WorldGenLevel level, StructureManager structureManager, ChunkGenerator generator, RandomSource random,
                                BoundingBox chunkBox, ChunkPos chunkPos, BlockPos pivot) {
            BlockState magicFence = ECAlloys.MAGIC_FENCE.get().defaultBlockState();
            BlockState stoneFence = ECAlloys.FORTIFIED_STONE_FENCE.get().defaultBlockState();
            BlockState fortified = ECMaterials.FORTIFIED_STONE.get().defaultBlockState();
            for (int i = 0; i < 4; i++) {
                int rad = 4 - i;
                int far = rad * 2;
                for (int dy = 0; dy < 16; dy++) {
                    int y = i * 16 + dy;
                    for (int dx = 0; dx <= far; dx++) {
                        for (int dz = 0; dz <= far; dz++) {
                            if ((dx == rad + 1 || dx == rad - 1) && (dz == rad + 1 || dz == rad - 1)) {
                                placeBlock(level, magicFence, i + dx, y, i + dz, chunkBox);
                                if (rad == 4 && dy == 0) {
                                    fillDown(level, magicFence, dx, -1, dz, chunkBox);
                                }
                            }
                            if ((dx == far || dx == 0 || dz == 0 || dz == far) && dy == 8) {
                                placeBlock(level, fortified, i + dx, y, i + dz, chunkBox);
                                if (rad == 1 && (dx == rad || dz == rad)) {
                                    createChest(level, chunkBox, random, i + dx, y + 1, i + dz, ResourceKey.create(Registries.LOOT_TABLE, HoannaLoot.TOWN_TOWER));
                                }
                            }
                            if ((dx == 0 || dx == far) && (dz == 0 || dz == far)) {
                                placeBlock(level, stoneFence, i + dx, y, i + dz, chunkBox);
                                if (dy == 0 && rad == 4) {
                                    fillDown(level, stoneFence, dx, -1, dz, chunkBox);
                                }
                            }
                        }
                    }
                    if (rad > 1) {
                        cornerPillars(level, fortified, i, far, y, dy == 15, chunkBox);
                    }
                }
                if (rad == 4) {
                    int[][] feet = {{1, 0}, {0, 1}, {7, 0}, {8, 1}, {1, 8}, {0, 7}, {7, 8}, {8, 7}};
                    for (int[] foot : feet) {
                        fillDown(level, fortified, foot[0], -1, foot[1], chunkBox);
                    }
                }
            }
        }

        private void cornerPillars(WorldGenLevel level, BlockState fortified, int i, int far, int y, boolean top, BoundingBox chunkBox) {
            placeBlock(level, fortified, i + 1, y, i, chunkBox);
            placeBlock(level, fortified, i, y, i + 1, chunkBox);
            placeBlock(level, fortified, i + far - 1, y, i, chunkBox);
            placeBlock(level, fortified, i + far, y, i + 1, chunkBox);
            placeBlock(level, fortified, i + 1, y, i + far, chunkBox);
            placeBlock(level, fortified, i, y, i + far - 1, chunkBox);
            placeBlock(level, fortified, i + far - 1, y, i + far, chunkBox);
            placeBlock(level, fortified, i + far, y, i + far - 1, chunkBox);
            if (top) {
                placeBlock(level, fortified, i + 1, y, i + 1, chunkBox);
                placeBlock(level, fortified, i + far - 1, y, i + 1, chunkBox);
                placeBlock(level, fortified, i + 1, y, i + far - 1, chunkBox);
                placeBlock(level, fortified, i + far - 1, y, i + far - 1, chunkBox);
            }
        }
    }

    // 共 F + 1 层：原作循环 i = 0..F 包含 F，最上一层超出原作自己的包围盒但照样盖了，这里包围盒按实际高度算。
    // 原作「不是水才清空」漏了 i × 5，这里按实际高度查。不逐格引爆：原作每镇约 650~1 300 次爆炸，炸进邻区块、结果看生成顺序。
    // 改成 i ≥ 1 的楼层按层缺损、一楼不动，另追加每栋 ≤ 3 个确定性弹坑；缺损逐格独立抽，只出零散单格小洞，成团的炸洞靠弹坑。
    // 所以墙和楼板的缺损从 0.35 降到 SHELL_DECAY：再高的话满墙都是均匀的小洞，弹坑的洞反而看不出来。
    public static final class House extends TownPiece {
        private static final String TAG_FLOORS = "F";
        private static final String TAG_RADIUS = "R";
        public static final float DEBRIS_DECAY = 0.6F;
        public static final float SHELL_DECAY = 0.25F;

        private final int floors;
        private final int radius;

        public House(int genDepth, BoundingBox box, Direction facing, long seed, int floors, int radius) {
            super(TownStructures.TOWN_HOUSE.get(), genDepth, box, facing, seed);
            this.floors = floors;
            this.radius = radius;
        }

        public House(CompoundTag tag) {
            super(TownStructures.TOWN_HOUSE.get(), tag);
            this.floors = tag.getInt(TAG_FLOORS);
            this.radius = tag.getInt(TAG_RADIUS);
        }

        @Override
        protected void saveExtra(StructurePieceSerializationContext context, CompoundTag tag) {
            tag.putInt(TAG_FLOORS, floors);
            tag.putInt(TAG_RADIUS, radius);
        }

        public int floors() {
            return floors;
        }

        public int radius() {
            return radius;
        }

        public static int height(int floors) {
            return HOUSE_FLOOR_Y + (floors + 1) * STOREY_HEIGHT;
        }

        public int storeyY(int storey) {
            return getWorldY(HOUSE_FLOOR_Y + storey * STOREY_HEIGHT);
        }

        @Override
        public void postProcess(WorldGenLevel level, StructureManager structureManager, ChunkGenerator generator, RandomSource random,
                                BoundingBox chunkBox, ChunkPos chunkPos, BlockPos pivot) {
            Block fortifiedBlock = ECMaterials.FORTIFIED_STONE.get();
            Block glassBlock = ECMaterials.FORTIFIED_GLASS.get();
            BlockState fortified = fortifiedBlock.defaultBlockState();
            BlockState glass = glassBlock.defaultBlockState();
            BlockState concrete = HoannaStructureBlocks.concrete();
            BlockState levitator = HoannaStructureBlocks.levitator();
            BlockState air = Blocks.AIR.defaultBlockState();
            int far = radius * 2;
            for (int i = 0; i <= floors; i++) {
                for (int dx = 0; dx <= far; dx++) {
                    for (int dz = 0; dz <= far; dz++) {
                        // 悬浮器没注册时（模块副本）退回空气：别在地面上挖洞，干脆不放
                        if (i == 0 && (dx == 0 || dx == far) && (dz == 0 || dz == far) && !levitator.isAir()) {
                            placeBlock(level, levitator, dx, 0, dz, chunkBox);
                        }
                        for (int dy = 0; dy < STOREY_HEIGHT; dy++) {
                            int y = HOUSE_FLOOR_Y + i * STOREY_HEIGHT + dy;
                            BlockState state = cell(level, chunkBox, dx, y, dz, dy, far, fortified, glass, concrete, air);
                            if (state != null) {
                                placeBlock(level, state, dx, y, dz, chunkBox);
                            }
                        }
                    }
                }
            }
            Block concreteBlock = concrete.getBlock();
            for (int i = 1; i <= floors; i++) {
                float share = i / (float) floors;
                int floorY = storeyY(i);
                BoundingBox storey = new BoundingBox(boundingBox.minX(), floorY, boundingBox.minZ(),
                        boundingBox.maxX(), floorY + STOREY_HEIGHT - 1, boundingBox.maxZ());
                StructureRuin.decay(level, chunkBox, storey, seed(), state -> state.is(concreteBlock) ? DEBRIS_DECAY * share
                        : state.is(fortifiedBlock) || state.is(glassBlock) ? SHELL_DECAY * share : 0F);
            }
        }

        // 原作依次写空气、碎石、楼板、墙、窗，后写的盖前写的；这里一次算出最终结果只写一次
        private BlockState cell(WorldGenLevel level, BoundingBox chunkBox, int dx, int y, int dz, int dy, int far, BlockState fortified,
                                BlockState glass, BlockState concrete, BlockState air) {
            boolean xWall = dx == 0 || dx == far;
            boolean zWall = dz == 0 || dz == far;
            if (xWall || zWall) {
                boolean window = dy > 0 && dy < 4 && (xWall && !zWall && dz > 1 && dz < far - 1 || zWall && !xWall && dx > 1 && dx < far - 1);
                return window ? glass : fortified;
            }
            if (dy == 0 || dy == 4) {
                return fortified;
            }
            if (localUnit(dx, y, dz, DEBRIS_SALT) * (dy + 1) < 1F) {
                return concrete;
            }
            return getBlock(level, dx, y, dz, chunkBox).is(Blocks.WATER) ? null : air;
        }
    }

    // 局部 y 0 是底座，即原作的 y −1，嵌在地面里；y 1 起是原作的 dy 0
    public static final class Spreader extends TownPiece {

        public Spreader(int genDepth, BoundingBox box, Direction facing, long seed) {
            super(TownStructures.TOWN_SPREADER.get(), genDepth, box, facing, seed);
        }

        public Spreader(CompoundTag tag) {
            super(TownStructures.TOWN_SPREADER.get(), tag);
        }

        @Override
        public void postProcess(WorldGenLevel level, StructureManager structureManager, ChunkGenerator generator, RandomSource random,
                                BoundingBox chunkBox, ChunkPos chunkPos, BlockPos pivot) {
            BlockState air = Blocks.AIR.defaultBlockState();
            BlockState plating = ECAlloys.MAGIC_PLATING.get().defaultBlockState();
            BlockState fortified = ECMaterials.FORTIFIED_STONE.get().defaultBlockState();
            BlockState magicFence = ECAlloys.MAGIC_FENCE.get().defaultBlockState();
            BlockState stoneFence = ECAlloys.FORTIFIED_STONE_FENCE.get().defaultBlockState();
            BlockState spreader = HoannaStructureBlocks.spreader();
            generateBox(level, chunkBox, 0, 1, 0, 2, 7, 2, air, air, false);
            for (int dx = 0; dx < 3; dx++) {
                for (int dz = 0; dz < 3; dz++) {
                    boolean center = dx == 1 && dz == 1;
                    boolean corner = (dx == 0 || dx == 2) && (dz == 0 || dz == 2);
                    if (center) {
                        placeBlock(level, plating, 1, 1, 1, chunkBox);
                        placeBlock(level, getBlock(level, 1, 0, 1, chunkBox).isAir() ? plating : fortified, 1, 0, 1, chunkBox);
                        for (int dy = 1; dy < 6; dy++) {
                            placeBlock(level, magicFence, 1, dy + 1, 1, chunkBox);
                        }
                        if (!spreader.isAir()) {
                            placeBlock(level, spreader, 1, 7, 1, chunkBox);
                        }
                    } else {
                        placeBlock(level, fortified, dx, 0, dz, chunkBox);
                        if (corner) {
                            for (int dy = 1; dy < 5; dy++) {
                                placeBlock(level, stoneFence, dx, dy + 1, dz, chunkBox);
                            }
                        }
                    }
                }
            }
        }
    }

    // 光源位置照原作，有两个在斜角上，看不见，不影响观感
    public static final class Torch extends TownPiece {

        public Torch(int genDepth, BoundingBox box, Direction facing, long seed) {
            super(TownStructures.TOWN_TORCH.get(), genDepth, box, facing, seed);
        }

        public Torch(CompoundTag tag) {
            super(TownStructures.TOWN_TORCH.get(), tag);
        }

        @Override
        public void postProcess(WorldGenLevel level, StructureManager structureManager, ChunkGenerator generator, RandomSource random,
                                BoundingBox chunkBox, ChunkPos chunkPos, BlockPos pivot) {
            BlockState air = Blocks.AIR.defaultBlockState();
            BlockState fence = HoannaStructureBlocks.voidFence();
            BlockState light = ECEssence.MAGIC_LIGHT.get().defaultBlockState();
            generateBox(level, chunkBox, 0, 0, 0, 2, 3, 2, air, air, false);
            for (int y = 0; y < 3; y++) {
                placeBlock(level, fence, 1, y, 1, chunkBox);
            }
            placeBlock(level, HoannaStructureBlocks.voidStone(), 1, 3, 1, chunkBox);
            placeBlock(level, light, 0, 3, 1, chunkBox);
            placeBlock(level, light, 1, 3, 0, chunkBox);
            placeBlock(level, light, 0, 3, 2, chunkBox);
            placeBlock(level, light, 2, 3, 0, chunkBox);
        }
    }

    // 放在拼件表末尾：同一区块里先盖完房子、铺完路再挖；包围盒必须是 craterBounds，坑底不低于海平面。
    // 房子的坑里强化石、强化玻璃系数用 HOUSE_SHELL_FACTOR：按抗爆分档是 0.2，半径 3~6 的坑在墙里只啃一两格，楼里只剩均匀的小洞。
    // 房子的坑只挖二楼楼板及以上：系数放大后坑心在地面 + 5 的会打穿一楼天花板，裁掉以后看上去是底下完好、越往上越破。
    // NBT 里带 TAG_FLOOR 的才按这两条挖；旧存档里的坑没有这一项照旧挖，挖了一半的坑剩下的区块和前面一致，不会断开。
    public static final class Crater extends HoannaStructurePiece {
        private static final String TAG_X = "CX";
        private static final String TAG_Y = "CY";
        private static final String TAG_Z = "CZ";
        private static final String TAG_RADIUS = "Rad";
        private static final String TAG_FLOOR = "Floor";
        public static final float HOUSE_SHELL_FACTOR = 0.5F;
        public static final int NO_FLOOR = Integer.MIN_VALUE;

        private final BlockPos center;
        private final float radius;
        private final int floorY;

        public Crater(int genDepth, BlockPos center, float radius, long seed) {
            this(genDepth, center, radius, seed, NO_FLOOR);
        }

        public Crater(int genDepth, BlockPos center, float radius, long seed, int floorY) {
            super(TownStructures.TOWN_CRATER.get(), genDepth, StructureRuin.craterBounds(center, radius), seed);
            this.center = center.immutable();
            this.radius = radius;
            this.floorY = floorY;
        }

        public Crater(CompoundTag tag) {
            super(TownStructures.TOWN_CRATER.get(), tag);
            this.center = new BlockPos(tag.getInt(TAG_X), tag.getInt(TAG_Y), tag.getInt(TAG_Z));
            this.radius = tag.getFloat(TAG_RADIUS);
            this.floorY = tag.contains(TAG_FLOOR, Tag.TAG_INT) ? tag.getInt(TAG_FLOOR) : NO_FLOOR;
        }

        @Override
        protected void saveExtra(StructurePieceSerializationContext context, CompoundTag tag) {
            tag.putInt(TAG_X, center.getX());
            tag.putInt(TAG_Y, center.getY());
            tag.putInt(TAG_Z, center.getZ());
            tag.putFloat(TAG_RADIUS, radius);
            if (floorY != NO_FLOOR) {
                tag.putInt(TAG_FLOOR, floorY);
            }
        }

        public BlockPos center() {
            return center;
        }

        public float radius() {
            return radius;
        }

        public int floorY() {
            return floorY;
        }

        public boolean isHouseCrater() {
            return floorY != NO_FLOOR;
        }

        public static float houseFactor(BlockState state) {
            return state.is(ECMaterials.FORTIFIED_STONE.get()) || state.is(ECMaterials.FORTIFIED_GLASS.get())
                    ? HOUSE_SHELL_FACTOR : StructureRuin.hardnessFactor(state);
        }

        @Override
        public void postProcess(WorldGenLevel level, StructureManager structureManager, ChunkGenerator generator, RandomSource random,
                                BoundingBox chunkBox, ChunkPos chunkPos, BlockPos pivot) {
            int seaLevel = generator.getSeaLevel();
            if (isHouseCrater()) {
                StructureRuin.carveCrater(level, chunkBox, center, radius, seed(), Math.max(seaLevel, floorY), Crater::houseFactor);
            } else {
                StructureRuin.carveCrater(level, chunkBox, center, radius, seed(), seaLevel);
            }
        }
    }
}
