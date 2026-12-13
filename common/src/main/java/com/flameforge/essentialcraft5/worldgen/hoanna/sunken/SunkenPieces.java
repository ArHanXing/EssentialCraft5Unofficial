package com.flameforge.essentialcraft5.worldgen.hoanna.sunken;

import com.flameforge.essentialcraft5.EssentialCraft5;
import com.flameforge.essentialcraft5.hoanna.nest.HoannaNests;
import com.flameforge.essentialcraft5.registry.ECMaterials;
import com.flameforge.essentialcraft5.registry.ECSunkenDistrict;
import com.flameforge.essentialcraft5.registry.ECVoid;
import com.flameforge.essentialcraft5.worldgen.hoanna.HoannaStructureBlocks;
import com.flameforge.essentialcraft5.worldgen.hoanna.HoannaStructurePiece;
import net.minecraft.core.BlockPos;
import net.minecraft.resources.ResourceKey;
import net.minecraft.core.registries.Registries;
import net.minecraft.core.Direction;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.tags.FluidTags;
import net.minecraft.util.RandomSource;
import net.minecraft.world.level.ChunkPos;
import net.minecraft.world.level.StructureManager;
import net.minecraft.world.level.WorldGenLevel;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.ChestBlock;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.chunk.ChunkGenerator;
import net.minecraft.world.level.levelgen.structure.BoundingBox;
import net.minecraft.world.level.levelgen.structure.pieces.StructurePieceSerializationContext;
import net.minecraft.world.level.levelgen.structure.pieces.StructurePieceType;

// 只经 put 写方块，同时查本拼件的包围盒和这一次的 chunkBox，往下补的地基也预留在包围盒里。
// 那一格本来是水或在海平面以下才放水，海平面以上的浅滩放空气，不在陆地上凭空放水；NBT 上线后只能加、不能改含义。
public final class SunkenPieces {

    public static final ResourceLocation CHEST_TABLE = EssentialCraft5.id("chests/sunken_district");
    public static final ResourceLocation NEST_TYPE = EssentialCraft5.id("sunken_guard");

    public static final int DOME_RADIUS = 9;
    public static final double DOME_INNER_SQ = 8.5D * 8.5D;
    public static final int DOME_FOUNDATION = 6;
    public static final int DOME_FIXTURE_OFFSET = 6;
    public static final int DOME_LAMP_OFFSET = 4;

    public static final int STOREY_HEIGHT = 5;
    public static final int HOUSE_FOUNDATION = 4;
    public static final float HOUSE_SHELL_DECAY = 0.35F;
    public static final float HOUSE_DEBRIS_DECAY = 0.6F;

    public static final int TOWER_HALF_WIDTH = 2;
    public static final int TOWER_SIZE = TOWER_HALF_WIDTH * 2 + 1;
    public static final int TOWER_FOUNDATION = 3;
    public static final float TOWER_BREAK_FROM = 0.45F;
    public static final float TOWER_BREAK_MAX = 0.7F;

    private static final long DEBRIS_SALT = 0x3C6EF372FE94F82BL;
    private static final long DECAY_SALT = 0xA54FF53A5F1D36F1L;
    private static final long TOWER_SALT = 0x510E527FADE682D1L;

    private SunkenPieces() {
    }

    public static boolean domeInterior(int dx, int dy, int dz) {
        return dy >= 1 && dx * dx + dy * dy + dz * dz < DOME_INNER_SQ;
    }

    // 六个邻格里有一个是里面就算外壳，这样里面每一格六面都挨着里面或外壳，水进不来
    public static boolean domeShell(int dx, int dy, int dz) {
        if (dy < 0 || domeInterior(dx, dy, dz)) {
            return false;
        }
        return domeInterior(dx + 1, dy, dz) || domeInterior(dx - 1, dy, dz) || domeInterior(dx, dy + 1, dz) || domeInterior(dx, dy - 1, dz)
                || domeInterior(dx, dy, dz + 1) || domeInterior(dx, dy, dz - 1);
    }

    public static BlockState domeShellBlock(int dx, int dy, int dz) {
        if (dy == 0) {
            return Math.abs(dx) == DOME_LAMP_OFFSET && Math.abs(dz) == DOME_LAMP_OFFSET ? Blocks.SEA_LANTERN.defaultBlockState()
                    : ECMaterials.FORTIFIED_STONE.get().defaultBlockState();
        }
        if (dx == 0 || dz == 0) {
            return ECMaterials.FORTIFIED_STONE.get().defaultBlockState();
        }
        return ECVoid.VOID_GLASS.get().defaultBlockState();
    }

    static BlockState fluidFor(WorldGenLevel level, BlockPos pos, int seaLevel) {
        return pos.getY() < seaLevel || level.getFluidState(pos).is(FluidTags.WATER) ? Blocks.WATER.defaultBlockState() : Blocks.AIR.defaultBlockState();
    }

    abstract static class SunkenPiece extends HoannaStructurePiece {

        SunkenPiece(StructurePieceType type, int genDepth, BoundingBox box, long seed) {
            super(type, genDepth, box, seed);
        }

        SunkenPiece(StructurePieceType type, CompoundTag tag) {
            super(type, tag);
        }

        protected final boolean put(WorldGenLevel level, BoundingBox chunkBox, BlockPos pos, BlockState state) {
            if (!boundingBox.isInside(pos) || !chunkBox.isInside(pos)) {
                return false;
            }
            level.setBlock(pos, state, Block.UPDATE_CLIENTS);
            if (needsShapeUpdate(state)) {
                requestShapeUpdate(level, pos);
            }
            return true;
        }

        protected final void foundation(WorldGenLevel level, BoundingBox chunkBox, int x, int y, int z, BlockState state) {
            BlockPos.MutableBlockPos pos = new BlockPos.MutableBlockPos(x, y, z);
            while (pos.getY() >= boundingBox.minY() && pos.getY() > level.getMinBuildHeight() && canFillThrough(level.getBlockState(pos))) {
                if (!put(level, chunkBox, pos.immutable(), state)) {
                    return;
                }
                pos.move(Direction.DOWN);
            }
        }

        protected final void chest(WorldGenLevel level, BoundingBox chunkBox, RandomSource random, BlockPos pos, Direction facing) {
            if (!boundingBox.isInside(pos) || !chunkBox.isInside(pos)) {
                return;
            }
            boolean water = level.getFluidState(pos).is(FluidTags.WATER);
            BlockState state = Blocks.CHEST.defaultBlockState().setValue(ChestBlock.FACING, facing).setValue(ChestBlock.WATERLOGGED, water);
            createChest(level, chunkBox, random, pos, ResourceKey.create(Registries.LOOT_TABLE, CHEST_TABLE), state);
        }
    }

    // 外壳逐格完整、不做缺损：穹顶里是空气，破一格水就进来
    public static final class Dome extends SunkenPiece {

        public Dome(int genDepth, BoundingBox box, long seed) {
            super(SunkenStructures.SUNKEN_DOME.get(), genDepth, box, seed);
        }

        public Dome(CompoundTag tag) {
            super(SunkenStructures.SUNKEN_DOME.get(), tag);
        }

        static Dome create(SunkenDistrictStructure.Planned planned, int ground, long seed) {
            int floor = ground - 1;
            Dome dome = new Dome(0, planned.box(floor - DOME_FOUNDATION, floor + DOME_RADIUS), seed);
            dome.setGroundY(ground);
            return dome;
        }

        public int centerX() {
            return (boundingBox.minX() + boundingBox.maxX()) / 2;
        }

        public int centerZ() {
            return (boundingBox.minZ() + boundingBox.maxZ()) / 2;
        }

        public int floorY() {
            return boundingBox.minY() + DOME_FOUNDATION;
        }

        public BlockPos altarPos() {
            return new BlockPos(centerX(), floorY() + 1, centerZ());
        }

        public BlockPos[] nestPositions() {
            return new BlockPos[]{altarPos().east(DOME_FIXTURE_OFFSET), altarPos().west(DOME_FIXTURE_OFFSET)};
        }

        public BlockPos[] chestPositions() {
            return new BlockPos[]{altarPos().south(DOME_FIXTURE_OFFSET), altarPos().north(DOME_FIXTURE_OFFSET)};
        }

        @Override
        public void postProcess(WorldGenLevel level, StructureManager structureManager, ChunkGenerator generator, RandomSource random,
                                BoundingBox chunkBox, ChunkPos chunkPos, BlockPos pivot) {
            int cx = centerX();
            int cz = centerZ();
            int floor = floorY();
            BlockState air = Blocks.AIR.defaultBlockState();
            BlockState fortified = ECMaterials.FORTIFIED_STONE.get().defaultBlockState();
            BlockPos.MutableBlockPos pos = new BlockPos.MutableBlockPos();
            for (int dx = -DOME_RADIUS; dx <= DOME_RADIUS; dx++) {
                for (int dz = -DOME_RADIUS; dz <= DOME_RADIUS; dz++) {
                    int x = cx + dx;
                    int z = cz + dz;
                    if (x < chunkBox.minX() || x > chunkBox.maxX() || z < chunkBox.minZ() || z > chunkBox.maxZ()) {
                        continue;
                    }
                    for (int dy = DOME_RADIUS; dy >= 0; dy--) {
                        pos.set(x, floor + dy, z);
                        if (domeInterior(dx, dy, dz)) {
                            put(level, chunkBox, pos.immutable(), air);
                        } else if (domeShell(dx, dy, dz)) {
                            put(level, chunkBox, pos.immutable(), domeShellBlock(dx, dy, dz));
                        }
                    }
                    if (domeShell(dx, 0, dz)) {
                        foundation(level, chunkBox, x, floor - 1, z, fortified);
                    }
                }
            }
            BlockPos altar = altarPos();
            put(level, chunkBox, altar, ECSunkenDistrict.SUNKEN_ALTAR.get().defaultBlockState());
            BlockPos[] chests = chestPositions();
            chest(level, chunkBox, random, chests[0], Direction.NORTH);
            chest(level, chunkBox, random, chests[1], Direction.SOUTH);
            for (BlockPos nest : nestPositions()) {
                if (boundingBox.isInside(nest) && chunkBox.isInside(nest)) {
                    HoannaNests.placeCore(level, nest, NEST_TYPE);
                }
            }
        }
    }

    // 城镇房子的缺损是变空气、挨着水不挖，在水底不适用，所以这里逐格算，缺掉的变成水
    public static final class House extends SunkenPiece {
        private static final String TAG_FLOORS = "F";
        private static final String TAG_RADIUS = "R";
        private static final String TAG_CHEST = "C";
        private static final String TAG_DOOR = "D";
        private static final Direction[] DOOR_DIRECTIONS = {Direction.NORTH, Direction.EAST, Direction.SOUTH, Direction.WEST};

        private final int floors;
        private final int radius;
        private final boolean hasChest;
        private final int door;

        public House(int genDepth, BoundingBox box, long seed) {
            this(genDepth, box, seed, 1, Math.max(1, (Math.min(box.getXSpan(), box.getZSpan()) - 1) / 2), false, 0);
        }

        public House(int genDepth, BoundingBox box, long seed, int floors, int radius, boolean hasChest, int door) {
            super(SunkenStructures.SUNKEN_HOUSE.get(), genDepth, box, seed);
            this.floors = Math.max(1, floors);
            this.radius = Math.max(1, radius);
            this.hasChest = hasChest;
            this.door = Math.floorMod(door, 4);
        }

        public House(CompoundTag tag) {
            super(SunkenStructures.SUNKEN_HOUSE.get(), tag);
            this.floors = Math.max(1, tag.getInt(TAG_FLOORS));
            this.radius = Math.max(1, tag.getInt(TAG_RADIUS));
            this.hasChest = tag.getBoolean(TAG_CHEST);
            this.door = Math.floorMod(tag.getInt(TAG_DOOR), 4);
        }

        static House create(SunkenDistrictStructure.Planned planned, int ground, long seed) {
            int slab = ground - 1;
            BoundingBox box = planned.box(slab - HOUSE_FOUNDATION, slab + (planned.floors() + 1) * STOREY_HEIGHT - 1);
            House house = new House(1, box, seed, planned.floors(), planned.radius(), planned.chest(), (int) Math.floorMod(mix(seed), 4L));
            house.setGroundY(ground);
            return house;
        }

        @Override
        protected void saveExtra(StructurePieceSerializationContext context, CompoundTag tag) {
            tag.putInt(TAG_FLOORS, floors);
            tag.putInt(TAG_RADIUS, radius);
            tag.putBoolean(TAG_CHEST, hasChest);
            tag.putInt(TAG_DOOR, door);
        }

        public int floors() {
            return floors;
        }

        public int radius() {
            return radius;
        }

        public boolean hasChest() {
            return hasChest;
        }

        public int door() {
            return door;
        }

        public Direction doorDirection() {
            return DOOR_DIRECTIONS[door];
        }

        public int slabY() {
            return boundingBox.minY() + HOUSE_FOUNDATION;
        }

        public BlockPos chestPos() {
            int far = radius * 2;
            int lx = door == 1 ? 1 : far - 1;
            int lz = door == 2 ? 1 : far - 1;
            return new BlockPos(boundingBox.minX() + lx, slabY() + 1, boundingBox.minZ() + lz);
        }

        @Override
        public void postProcess(WorldGenLevel level, StructureManager structureManager, ChunkGenerator generator, RandomSource random,
                                BoundingBox chunkBox, ChunkPos chunkPos, BlockPos pivot) {
            int seaLevel = generator.getSeaLevel();
            BlockState fortified = ECMaterials.FORTIFIED_STONE.get().defaultBlockState();
            BlockState glass = ECMaterials.FORTIFIED_GLASS.get().defaultBlockState();
            BlockState concrete = HoannaStructureBlocks.concrete();
            int far = radius * 2;
            int slab = slabY();
            int x0 = boundingBox.minX();
            int z0 = boundingBox.minZ();
            BlockPos.MutableBlockPos pos = new BlockPos.MutableBlockPos();
            // 箱子那一格先留成水（不放碎石），箱子按这一格的水决定含不含水
            BlockPos chestAt = hasChest ? chestPos() : null;
            for (int i = 0; i <= floors; i++) {
                float share = i / (float) floors;
                for (int dy = 0; dy < STOREY_HEIGHT; dy++) {
                    int y = slab + i * STOREY_HEIGHT + dy;
                    for (int dx = 0; dx <= far; dx++) {
                        for (int dz = 0; dz <= far; dz++) {
                            pos.set(x0 + dx, y, z0 + dz);
                            if (!chunkBox.isInside(pos)) {
                                continue;
                            }
                            BlockState state = cell(dx, y, dz, dy, far, fortified, glass, concrete);
                            boolean shell = state == fortified || state == glass;
                            boolean decayed = i >= 1 && state != null
                                    && unit(posHash(pos.getX(), y, pos.getZ(), seed() ^ DECAY_SALT)) < (shell ? HOUSE_SHELL_DECAY : HOUSE_DEBRIS_DECAY) * share;
                            boolean doorway = i == 0 && isDoorway(dx, dy, dz, far);
                            if (state == null || decayed || doorway || pos.equals(chestAt)) {
                                state = fluidFor(level, pos, seaLevel);
                            }
                            put(level, chunkBox, pos.immutable(), state);
                        }
                    }
                }
            }
            for (int dx : new int[]{0, far}) {
                for (int dz : new int[]{0, far}) {
                    foundation(level, chunkBox, x0 + dx, slab - 1, z0 + dz, fortified);
                }
            }
            if (hasChest) {
                chest(level, chunkBox, random, chestPos(), doorDirection());
            }
        }

        private boolean isDoorway(int dx, int dy, int dz, int far) {
            if (dy < 1 || dy > 2) {
                return false;
            }
            int mid = far / 2;
            return switch (door) {
                case 0 -> dz == 0 && dx == mid;
                case 1 -> dx == far && dz == mid;
                case 2 -> dz == far && dx == mid;
                default -> dx == 0 && dz == mid;
            };
        }

        private BlockState cell(int dx, int y, int dz, int dy, int far, BlockState fortified, BlockState glass, BlockState concrete) {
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
            return null;
        }
    }

    public static final class Tower extends SunkenPiece {
        private static final String TAG_ALONG_X = "X";

        private final boolean alongX;

        public Tower(int genDepth, BoundingBox box, long seed) {
            this(genDepth, box, seed, box.getXSpan() >= box.getZSpan());
        }

        public Tower(int genDepth, BoundingBox box, long seed, boolean alongX) {
            super(SunkenStructures.SUNKEN_TOWER.get(), genDepth, box, seed);
            this.alongX = alongX;
        }

        public Tower(CompoundTag tag) {
            super(SunkenStructures.SUNKEN_TOWER.get(), tag);
            this.alongX = tag.getBoolean(TAG_ALONG_X);
        }

        static Tower create(SunkenDistrictStructure.Planned planned, int ground, long seed) {
            int base = ground - 1;
            Tower tower = new Tower(1, planned.box(base - TOWER_FOUNDATION, base + TOWER_SIZE - 1), seed, planned.alongX());
            tower.setGroundY(ground);
            return tower;
        }

        @Override
        protected void saveExtra(StructurePieceSerializationContext context, CompoundTag tag) {
            tag.putBoolean(TAG_ALONG_X, alongX);
        }

        public boolean alongX() {
            return alongX;
        }

        public int length() {
            return alongX ? boundingBox.getXSpan() : boundingBox.getZSpan();
        }

        @Override
        public void postProcess(WorldGenLevel level, StructureManager structureManager, ChunkGenerator generator, RandomSource random,
                                BoundingBox chunkBox, ChunkPos chunkPos, BlockPos pivot) {
            int seaLevel = generator.getSeaLevel();
            BlockState fortified = ECMaterials.FORTIFIED_STONE.get().defaultBlockState();
            BlockState glass = ECMaterials.FORTIFIED_GLASS.get().defaultBlockState();
            BlockState band = HoannaStructureBlocks.voidStone();
            int length = length();
            int base = boundingBox.minY() + TOWER_FOUNDATION;
            int across = Math.min(TOWER_SIZE, alongX ? boundingBox.getZSpan() : boundingBox.getXSpan());
            BlockPos.MutableBlockPos pos = new BlockPos.MutableBlockPos();
            for (int a = 0; a < length; a++) {
                float t = length <= 1 ? 0F : a / (float) (length - 1);
                float breakChance = t <= TOWER_BREAK_FROM ? 0F : (t - TOWER_BREAK_FROM) / (1F - TOWER_BREAK_FROM) * TOWER_BREAK_MAX;
                for (int u = 0; u < across; u++) {
                    for (int v = 0; v < TOWER_SIZE; v++) {
                        int x = alongX ? boundingBox.minX() + a : boundingBox.minX() + u;
                        int z = alongX ? boundingBox.minZ() + u : boundingBox.minZ() + a;
                        pos.set(x, base + v, z);
                        if (!chunkBox.isInside(pos)) {
                            continue;
                        }
                        boolean side = u == 0 || u == across - 1;
                        boolean shell = side || v == 0 || v == TOWER_SIZE - 1;
                        BlockState state;
                        if (!shell) {
                            state = fluidFor(level, pos, seaLevel);
                        } else if (v > 0 && breakChance > 0F && unit(posHash(x, pos.getY(), z, seed() ^ TOWER_SALT)) < breakChance) {
                            state = fluidFor(level, pos, seaLevel);
                        } else if (a % 4 == 0) {
                            state = band;
                        } else if (side && v == TOWER_SIZE / 2 && a % 4 == 2) {
                            state = glass;
                        } else {
                            state = fortified;
                        }
                        put(level, chunkBox, pos.immutable(), state);
                    }
                }
                if (a % 3 == 0) {
                    for (int u = 0; u < across; u += Math.max(1, across - 1)) {
                        int x = alongX ? boundingBox.minX() + a : boundingBox.minX() + u;
                        int z = alongX ? boundingBox.minZ() + u : boundingBox.minZ() + a;
                        foundation(level, chunkBox, x, base - 1, z, fortified);
                    }
                }
            }
        }
    }
}
