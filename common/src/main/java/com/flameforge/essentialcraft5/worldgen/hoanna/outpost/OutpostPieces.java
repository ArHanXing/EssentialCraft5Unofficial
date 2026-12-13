package com.flameforge.essentialcraft5.worldgen.hoanna.outpost;

import com.flameforge.essentialcraft5.EssentialCraft5;
import com.flameforge.essentialcraft5.hoanna.nest.HoannaNests;
import com.flameforge.essentialcraft5.registry.ECEssence;
import com.flameforge.essentialcraft5.registry.ECInquisitoriumOutpost;
import com.flameforge.essentialcraft5.registry.ECMaterials;
import com.flameforge.essentialcraft5.worldgen.hoanna.HoannaStructureBlocks;
import com.flameforge.essentialcraft5.worldgen.hoanna.HoannaStructurePiece;
import net.minecraft.core.BlockPos;
import net.minecraft.resources.ResourceKey;
import net.minecraft.core.registries.Registries;
import net.minecraft.core.Direction;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.tags.BlockTags;
import net.minecraft.util.Mth;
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

// 只动天然方块：削平、铺地板、补地基只碰 outpost_clearable 标签和可替换不含液体的格子，有方块实体的一律不动。
// 拼件 NBT 上线后只能加字段、不能改含义；拼件都不设朝向，局部坐标就是世界坐标。
public final class OutpostPieces {

    public static final ResourceLocation CHEST_LOOT = EssentialCraft5.id("chests/inquisitorium_outpost");
    public static final ResourceLocation CAMP_NEST = EssentialCraft5.id("outpost_camp");
    public static final float MISSING_TILE = 0.15F;
    public static final float CAMP_MISSING_TILE = 0.2F;

    private static final long SALT_MISSING = 0x5DEECE66DL;
    private static final long SALT_BROKEN = 0x2545F4914F6CDD1DL;

    private OutpostPieces() {
    }

    @SuppressWarnings("deprecation")
    public static boolean clearable(BlockState state) {
        if (state.hasBlockEntity()) {
            return false;
        }
        return state.is(ECInquisitoriumOutpost.OUTPOST_CLEARABLE) || (state.canBeReplaced() && state.getFluidState().isEmpty());
    }

    public static boolean fillable(BlockState state) {
        if (state.hasBlockEntity()) {
            return false;
        }
        return state.isAir() || !state.getFluidState().isEmpty() || state.canBeReplaced() || state.is(ECInquisitoriumOutpost.OUTPOST_CLEARABLE);
    }

    public static boolean openBelow(BlockState state) {
        return !state.hasBlockEntity() && HoannaStructurePiece.canFillThrough(state);
    }

    public static boolean outpostBlock(BlockState state) {
        return state.is(ECMaterials.FORTIFIED_STONE.get()) || state.equals(HoannaStructureBlocks.voidStone()) || state.is(Blocks.COBBLED_DEEPSLATE);
    }

    public static boolean buildable(BlockState state) {
        return fillable(state) || (!state.hasBlockEntity() && outpostBlock(state));
    }

    public static BlockState tile(int dx, int dz) {
        int ring = (int) (Math.sqrt(dx * dx + dz * dz) / 3D);
        double angle = Math.atan2(dz, dx) + Math.PI;
        int sector = Mth.floor(angle / (Math.PI / 4D)) & 7;
        return ((ring + sector) & 1) == 0 ? HoannaStructureBlocks.voidStone() : fortified();
    }

    static BlockState fortified() {
        return ECMaterials.FORTIFIED_STONE.get().defaultBlockState();
    }

    static BlockState rubble() {
        return Blocks.COBBLED_DEEPSLATE.defaultBlockState();
    }

    static void put(WorldGenLevel level, BoundingBox chunkBox, BlockPos pos, BlockState state) {
        if (chunkBox.isInside(pos)) {
            level.setBlock(pos, state, Block.UPDATE_CLIENTS);
        }
    }

    public static final class Arena extends HoannaStructurePiece {

        public Arena(int genDepth, BoundingBox box, long seed) {
            super(OutpostStructures.OUTPOST_ARENA.get(), genDepth, box, seed);
        }

        public Arena(CompoundTag tag) {
            super(OutpostStructures.OUTPOST_ARENA.get(), tag);
        }

        public int centerX() {
            return boundingBox.minX() + InquisitoriumOutpostStructure.ARENA_RADIUS;
        }

        public int centerZ() {
            return boundingBox.minZ() + InquisitoriumOutpostStructure.ARENA_RADIUS;
        }

        public int floorY() {
            return groundY() - 1;
        }

        public boolean inDisc(int x, int z) {
            int dx = x - centerX();
            int dz = z - centerZ();
            double r = InquisitoriumOutpostStructure.ARENA_RADIUS + 0.5D;
            return dx * dx + dz * dz <= r * r;
        }

        @Override
        @SuppressWarnings("deprecation")
        public void postProcess(WorldGenLevel level, StructureManager structureManager, ChunkGenerator generator, RandomSource random,
                                BoundingBox chunkBox, ChunkPos chunkPos, BlockPos pivot) {
            if (!hasGround()) {
                return;
            }
            int floor = floorY();
            int minX = Math.max(boundingBox.minX(), chunkBox.minX());
            int maxX = Math.min(boundingBox.maxX(), chunkBox.maxX());
            int minZ = Math.max(boundingBox.minZ(), chunkBox.minZ());
            int maxZ = Math.min(boundingBox.maxZ(), chunkBox.maxZ());
            BlockPos.MutableBlockPos pos = new BlockPos.MutableBlockPos();
            BlockState air = Blocks.AIR.defaultBlockState();
            for (int x = minX; x <= maxX; x++) {
                for (int z = minZ; z <= maxZ; z++) {
                    if (!inDisc(x, z)) {
                        continue;
                    }
                    for (int y = floor + 1; y <= floor + InquisitoriumOutpostStructure.CLEAR_HEIGHT; y++) {
                        BlockState state = level.getBlockState(pos.set(x, y, z));
                        if (!state.isAir() && clearable(state)) {
                            put(level, chunkBox, pos, air);
                        }
                    }
                    BlockState at = level.getBlockState(pos.set(x, floor, z));
                    if (fillable(at)) {
                        BlockState tile;
                        if (unitAt(x, floor, z, SALT_MISSING) < MISSING_TILE) {
                            tile = at.isSolid() && at.getFluidState().isEmpty() && !at.canBeReplaced() && !at.is(BlockTags.LEAVES) ? at : rubble();
                        } else {
                            tile = tile(x - centerX(), z - centerZ());
                        }
                        if (tile != at) {
                            put(level, chunkBox, pos, tile);
                        }
                    }
                    BlockState foundation = fortified();
                    for (int y = floor - 1; y >= floor - InquisitoriumOutpostStructure.FILL_DEPTH && y > level.getMinBuildHeight(); y--) {
                        BlockState below = level.getBlockState(pos.set(x, y, z));
                        if (!openBelow(below)) {
                            break;
                        }
                        put(level, chunkBox, pos, foundation);
                    }
                }
            }
        }
    }

    public static final class Pylon extends HoannaStructurePiece {

        public static final String TAG_HEIGHT = "ec5_height";
        public static final String TAG_BROKEN = "ec5_broken";

        private final int height;
        private final boolean broken;

        public Pylon(int genDepth, BoundingBox box, long seed, int height, boolean broken) {
            super(OutpostStructures.OUTPOST_PYLON.get(), genDepth, box, seed);
            this.height = height;
            this.broken = broken;
        }

        public Pylon(int genDepth, BoundingBox box, long seed) {
            this(genDepth, box, seed, InquisitoriumOutpostStructure.PYLON_MIN, false);
        }

        public Pylon(CompoundTag tag) {
            super(OutpostStructures.OUTPOST_PYLON.get(), tag);
            this.height = tag.getInt(TAG_HEIGHT);
            this.broken = tag.getBoolean(TAG_BROKEN);
        }

        @Override
        protected void saveExtra(StructurePieceSerializationContext context, CompoundTag tag) {
            tag.putInt(TAG_HEIGHT, height);
            tag.putBoolean(TAG_BROKEN, broken);
        }

        public int height() {
            return height;
        }

        public boolean broken() {
            return broken;
        }

        public int columnHeight(int x, int z) {
            if (!broken) {
                return height;
            }
            return Math.max(1, height - (unitAt(x, 0, z, SALT_BROKEN) < 0.5F ? 1 : 0));
        }

        @Override
        public void postProcess(WorldGenLevel level, StructureManager structureManager, ChunkGenerator generator, RandomSource random,
                                BoundingBox chunkBox, ChunkPos chunkPos, BlockPos pivot) {
            if (!hasGround()) {
                return;
            }
            int floor = groundY() - 1;
            BlockState stone = HoannaStructureBlocks.voidStone();
            Block foundation = ECMaterials.FORTIFIED_STONE.get();
            BlockPos.MutableBlockPos pos = new BlockPos.MutableBlockPos();
            for (int x = boundingBox.minX(); x <= boundingBox.maxX(); x++) {
                for (int z = boundingBox.minZ(); z <= boundingBox.maxZ(); z++) {
                    if (!chunkBox.isInside(pos.set(x, floor, z))) {
                        continue;
                    }
                    int top = floor + columnHeight(x, z);
                    for (int y = floor; y <= top; y++) {
                        if (buildable(level.getBlockState(pos.set(x, y, z)))) {
                            put(level, chunkBox, pos, stone);
                        }
                    }
                    for (int y = floor - 1; y >= floor - InquisitoriumOutpostStructure.PYLON_SUPPORT && y > level.getMinBuildHeight(); y--) {
                        BlockState below = level.getBlockState(pos.set(x, y, z));
                        if (!openBelow(below) && !below.is(foundation)) {
                            break;
                        }
                        put(level, chunkBox, pos, stone);
                    }
                }
            }
            if (!broken) {
                BlockPos light = new BlockPos(boundingBox.minX(), floor + height + 1, boundingBox.minZ());
                if (chunkBox.isInside(light) && level.getBlockState(light).isAir()) {
                    put(level, chunkBox, light, ECEssence.MAGIC_LIGHT.get().defaultBlockState());
                }
            }
        }
    }

    // 召审判庭哨兵要站在中心：离坐标 0 格、露天
    public static final class Dais extends HoannaStructurePiece {

        public Dais(int genDepth, BoundingBox box, long seed) {
            super(OutpostStructures.OUTPOST_DAIS.get(), genDepth, box, seed);
        }

        public Dais(CompoundTag tag) {
            super(OutpostStructures.OUTPOST_DAIS.get(), tag);
        }

        @Override
        public void postProcess(WorldGenLevel level, StructureManager structureManager, ChunkGenerator generator, RandomSource random,
                                BoundingBox chunkBox, ChunkPos chunkPos, BlockPos pivot) {
            if (!hasGround()) {
                return;
            }
            int floor = groundY() - 1;
            BlockState dais = ECInquisitoriumOutpost.INQUISITORIUM_DAIS.get().defaultBlockState();
            BlockPos.MutableBlockPos pos = new BlockPos.MutableBlockPos();
            for (int x = boundingBox.minX(); x <= boundingBox.maxX(); x++) {
                for (int z = boundingBox.minZ(); z <= boundingBox.maxZ(); z++) {
                    if (buildable(level.getBlockState(pos.set(x, floor, z)))) {
                        put(level, chunkBox, pos, fortified());
                    }
                    if (buildable(level.getBlockState(pos.set(x, floor + 1, z)))) {
                        put(level, chunkBox, pos, dais);
                    }
                }
            }
        }
    }

    // 整个落在一个区块里，地面才能在这里按本区块已有的方块找：只有这一个区块写它，没有竞态，不用在布局时多算噪声列
    public static final class Camp extends HoannaStructurePiece {

        private static final long SALT_CHEST = 0x632BE59BD9B4E019L;

        public Camp(int genDepth, BoundingBox box, long seed) {
            super(OutpostStructures.OUTPOST_CAMP.get(), genDepth, box, seed);
        }

        public Camp(CompoundTag tag) {
            super(OutpostStructures.OUTPOST_CAMP.get(), tag);
        }

        public int centerX() {
            return boundingBox.minX() + InquisitoriumOutpostStructure.CAMP_HALF;
        }

        public int centerZ() {
            return boundingBox.minZ() + InquisitoriumOutpostStructure.CAMP_HALF;
        }

        // 不读高度图：世界生成里的 WG 高度图和完整区块里的不是同一张
        @SuppressWarnings("deprecation")
        public int findGround(WorldGenLevel level) {
            int x = centerX();
            int z = centerZ();
            int top = Math.min(boundingBox.maxY() - 6, level.getMaxBuildHeight() - 6);
            BlockPos.MutableBlockPos pos = new BlockPos.MutableBlockPos();
            for (int y = top; y >= Math.max(boundingBox.minY(), level.getMinBuildHeight()); y--) {
                BlockState state = level.getBlockState(pos.set(x, y, z));
                if (state.isAir() || !state.getFluidState().isEmpty() || state.canBeReplaced() || state.is(BlockTags.LEAVES) || state.is(BlockTags.LOGS)) {
                    continue;
                }
                return y < top && state.isSolid() ? y : Integer.MIN_VALUE;
            }
            return Integer.MIN_VALUE;
        }

        @Override
        public void postProcess(WorldGenLevel level, StructureManager structureManager, ChunkGenerator generator, RandomSource random,
                                BoundingBox chunkBox, ChunkPos chunkPos, BlockPos pivot) {
            int cx = centerX();
            int cz = centerZ();
            if (!chunkBox.isInside(new BlockPos(cx, chunkBox.minY(), cz))) {
                return;
            }
            int ground = findGround(level);
            if (ground == Integer.MIN_VALUE) {
                return;
            }
            int half = InquisitoriumOutpostStructure.CAMP_HALF;
            BlockPos.MutableBlockPos pos = new BlockPos.MutableBlockPos();
            BlockState air = Blocks.AIR.defaultBlockState();
            for (int dx = -half; dx <= half; dx++) {
                for (int dz = -half; dz <= half; dz++) {
                    int x = cx + dx;
                    int z = cz + dz;
                    for (int y = ground + 1; y <= ground + 4; y++) {
                        BlockState state = level.getBlockState(pos.set(x, y, z));
                        if (!state.isAir() && clearable(state)) {
                            put(level, chunkBox, pos, air);
                        }
                    }
                    if (Math.abs(dx) <= 2 && Math.abs(dz) <= 2) {
                        BlockState at = level.getBlockState(pos.set(x, ground, z));
                        if (fillable(at) && unitAt(x, ground, z, SALT_MISSING) >= CAMP_MISSING_TILE) {
                            put(level, chunkBox, pos, ((dx + dz) & 1) == 0 ? fortified() : HoannaStructureBlocks.voidStone());
                        }
                    }
                }
            }
            for (int sx = -1; sx <= 1; sx += 2) {
                for (int sz = -1; sz <= 1; sz += 2) {
                    BlockPos post = new BlockPos(cx + sx * half, ground + 1, cz + sz * half);
                    if (level.getBlockState(post).isAir()) {
                        put(level, chunkBox, post, HoannaStructureBlocks.voidStone());
                        placeBlock(level, HoannaStructureBlocks.voidFence(), post.getX(), post.getY() + 1, post.getZ(), chunkBox);
                    }
                }
            }
            BlockPos core = new BlockPos(cx, ground + 1, cz);
            if (chunkBox.isInside(core) && !level.getBlockState(core).hasBlockEntity()) {
                HoannaNests.placeCore(level, core, CAMP_NEST);
            }
            BlockPos chest = new BlockPos(cx + 2, ground + 1, cz);
            if (chunkBox.isInside(chest) && !level.getBlockState(chest).hasBlockEntity()) {
                createChest(level, chunkBox, RandomSource.create(mix(seed() ^ SALT_CHEST)), chest, ResourceKey.create(Registries.LOOT_TABLE, CHEST_LOOT),
                        Blocks.CHEST.defaultBlockState().setValue(ChestBlock.FACING, Direction.WEST));
            }
        }
    }
}
