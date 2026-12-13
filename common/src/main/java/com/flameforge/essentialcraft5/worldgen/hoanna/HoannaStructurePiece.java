package com.flameforge.essentialcraft5.worldgen.hoanna;

import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.Tag;
import net.minecraft.util.Mth;
import net.minecraft.world.level.LevelAccessor;
import net.minecraft.world.level.WorldGenLevel;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.CrossCollisionBlock;
import net.minecraft.world.level.block.LadderBlock;
import net.minecraft.world.level.block.TorchBlock;
import net.minecraft.world.level.block.WallBlock;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.chunk.ChunkAccess;
import net.minecraft.world.level.chunk.ImposterProtoChunk;
import net.minecraft.world.level.chunk.LevelChunk;
import net.minecraft.world.level.levelgen.Heightmap;
import net.minecraft.world.level.levelgen.structure.BoundingBox;
import net.minecraft.world.level.levelgen.structure.Structure;
import net.minecraft.world.level.levelgen.structure.StructurePiece;
import net.minecraft.world.level.levelgen.structure.pieces.StructurePieceSerializationContext;
import net.minecraft.world.level.levelgen.structure.pieces.StructurePieceType;

import java.util.Set;

// 原版 placeBlock 只给原版栅栏、火把、梯子、铁栏杆登记形状后处理，EC 的栅栏不在名单里会成孤柱，所以这里补；拼件里一律放默认状态。
// postProcess 的 random 按区块播种，跨区块的拼件两边对不上；按位置的随机用 posHash / unit，只看世界坐标和存进 NBT 的 seed。
// 地面高度在生成阶段算好存进 groundY：跨区块并行 postProcess 时现算有竞态（塔断两截）；groundYAt 每次约 3 ms，能少取就少取。
// 拼件类型的注册名写进区块存档，上线后不能改名；postProcess 只写传进来的 chunkBox，不改别的区块。
public abstract class HoannaStructurePiece extends StructurePiece {

    public static final int NO_GROUND = Integer.MIN_VALUE;
    public static final String TAG_SEED = "ec5_seed";
    public static final String TAG_GROUND = "ec5_ground";
    public static final int DEFAULT_FILL_DEPTH = 64;

    // 原版 SHAPE_CHECK_BLOCKS 是私有的，抄一份；名单里的方块原版 placeBlock 已经登记过后处理
    private static final Set<Block> VANILLA_SHAPE_CHECK = Set.of(Blocks.NETHER_BRICK_FENCE, Blocks.TORCH, Blocks.WALL_TORCH, Blocks.OAK_FENCE,
            Blocks.SPRUCE_FENCE, Blocks.DARK_OAK_FENCE, Blocks.ACACIA_FENCE, Blocks.BIRCH_FENCE, Blocks.JUNGLE_FENCE, Blocks.LADDER, Blocks.IRON_BARS);

    private final long seed;
    private int groundY = NO_GROUND;

    protected HoannaStructurePiece(StructurePieceType type, int genDepth, BoundingBox box, long seed) {
        super(type, genDepth, box);
        this.seed = seed;
        // 原版这个构造器不设镜像 / 旋转（留 null），子类忘了 setOrientation 时 placeBlock 会空指针；先按「无朝向」设好，子类要朝向再覆盖
        setOrientation(null);
    }

    protected HoannaStructurePiece(StructurePieceType type, CompoundTag tag) {
        super(type, tag);
        this.seed = tag.getLong(TAG_SEED);
        this.groundY = tag.contains(TAG_GROUND, Tag.TAG_INT) ? tag.getInt(TAG_GROUND) : NO_GROUND;
    }

    @Override
    protected final void addAdditionalSaveData(StructurePieceSerializationContext context, CompoundTag tag) {
        tag.putLong(TAG_SEED, seed);
        if (groundY != NO_GROUND) {
            tag.putInt(TAG_GROUND, groundY);
        }
        saveExtra(context, tag);
    }

    // 键名别和 TAG_SEED、TAG_GROUND 以及原版的 id / BB / O / GD 撞
    protected void saveExtra(StructurePieceSerializationContext context, CompoundTag tag) {
    }

    public final long seed() {
        return seed;
    }

    // 同一个拼件里几种互不相关的随机，给种子异或不同的 salt
    public static long posHash(int x, int y, int z, long seed) {
        return Mth.getSeed(x, y, z) ^ seed;
    }

    public final long posHash(int x, int y, int z) {
        return posHash(x, y, z, seed);
    }

    // 先过一遍 SplitMix64 混合，不然挨着的格子取值相关
    public static float unit(long hash) {
        return (mix(hash) >>> 40) * 0x1.0p-24F;
    }

    public final float unitAt(int x, int y, int z, long salt) {
        return unit(posHash(x, y, z, seed ^ salt));
    }

    protected final float localUnit(int x, int y, int z, long salt) {
        return unitAt(getWorldX(x, z), getWorldY(y), getWorldZ(x, z), salt);
    }

    public static long mix(long z) {
        z = (z ^ (z >>> 30)) * 0xBF58476D1CE4E5B9L;
        z = (z ^ (z >>> 27)) * 0x94D049BB133111EBL;
        return z ^ (z >>> 31);
    }

    public final int groundY() {
        return groundY;
    }

    public final boolean hasGround() {
        return groundY != NO_GROUND;
    }

    public final void setGroundY(int groundY) {
        this.groundY = groundY;
    }

    // 只在生成阶段调：每次新建 NoiseChunk 算一整列约 3 ms，/locate、探索类指南针会让它在服务端主线程上跑
    public static int groundYAt(Structure.GenerationContext context, int x, int z, Heightmap.Types type) {
        return context.chunkGenerator().getFirstFreeHeight(x, z, type, context.heightAccessor(), context.randomState());
    }

    // 对应原作「地面上第一格空气、最低 63」。5 列约 15 ms，件多的结构别用，城镇每件只取中心 1 列。
    // 用 OCEAN_FLOOR_WG 时水底算地面，要传海平面托底。
    public static int averageGroundY(Structure.GenerationContext context, BoundingBox box, Heightmap.Types type, int floor) {
        BlockPos center = box.getCenter();
        int sum = groundYAt(context, box.minX(), box.minZ(), type)
                + groundYAt(context, box.maxX(), box.minZ(), type)
                + groundYAt(context, box.minX(), box.maxZ(), type)
                + groundYAt(context, box.maxX(), box.maxZ(), type)
                + groundYAt(context, center.getX(), center.getZ(), type);
        return Math.max(floor, Math.floorDiv(sum, 5));
    }

    public final int placeOnGround(Structure.GenerationContext context, Heightmap.Types type, int floor, int yOffset) {
        int ground = averageGroundY(context, boundingBox, type, floor);
        setGroundY(ground);
        move(0, ground + yOffset - boundingBox.minY(), 0);
        return ground;
    }

    // 火把放在半空会被形状更新拆掉，要挂墙的用墙上火把
    public static boolean needsShapeUpdate(BlockState state) {
        Block block = state.getBlock();
        return block instanceof CrossCollisionBlock || block instanceof WallBlock || block instanceof TorchBlock || block instanceof LadderBlock;
    }

    @Override
    protected void placeBlock(WorldGenLevel level, BlockState state, int x, int y, int z, BoundingBox chunkBox) {
        super.placeBlock(level, state, x, y, z, chunkBox);
        if (needsShapeUpdate(state)) {
            BlockPos pos = getWorldPos(x, y, z);
            if (chunkBox.isInside(pos) && level.getBlockState(pos).is(state.getBlock())) {
                requestShapeUpdate(level, level.getChunk(pos), pos, VANILLA_SHAPE_CHECK.contains(state.getBlock()));
            }
        }
    }

    // 调用方保证 pos 在 chunkBox 里。生成中的区块只登记后处理，等四周邻居都生成完再算，跨区块的连接才对；
    // 完整区块没有后处理阶段，当场算。
    public static void requestShapeUpdate(WorldGenLevel level, BlockPos pos) {
        requestShapeUpdate(level, level.getChunk(pos), pos, false);
    }

    // 完整区块上原版只打一条警告、不算形状，所以 alreadyMarked 时也要当场算
    public static void requestShapeUpdate(LevelAccessor level, ChunkAccess chunk, BlockPos pos, boolean alreadyMarked) {
        if (chunk instanceof LevelChunk || chunk instanceof ImposterProtoChunk) {
            BlockState state = level.getBlockState(pos);
            BlockState updated = Block.updateFromNeighbourShapes(state, level, pos);
            if (updated != state) {
                level.setBlock(pos, updated, Block.UPDATE_CLIENTS | Block.UPDATE_KNOWN_SHAPE);
            }
        } else if (!alreadyMarked) {
            chunk.markPosForPostprocessing(pos);
        }
    }

    // 不用原版 fillColumnDown：它没有深度上限，悬崖边能一路补到世界底部附近，碰到草丛又会停、柱子悬在草上
    protected int fillDown(WorldGenLevel level, BlockState state, int x, int y, int z, BoundingBox chunkBox, int maxDepth) {
        BlockPos.MutableBlockPos pos = getWorldPos(x, y, z);
        int bottom = level.getMinBuildHeight() + 1;
        boolean shape = needsShapeUpdate(state);
        int placed = 0;
        while (placed < maxDepth && pos.getY() > bottom && chunkBox.isInside(pos) && canFillThrough(level.getBlockState(pos))) {
            level.setBlock(pos, state, Block.UPDATE_CLIENTS);
            if (shape) {
                requestShapeUpdate(level, pos);
            }
            placed++;
            pos.move(Direction.DOWN);
        }
        return placed;
    }

    protected int fillDown(WorldGenLevel level, BlockState state, int x, int y, int z, BoundingBox chunkBox) {
        return fillDown(level, state, x, y, z, chunkBox, DEFAULT_FILL_DEPTH);
    }

    public static boolean canFillThrough(BlockState state) {
        return state.isAir() || state.liquid() || state.canBeReplaced() || state.is(Blocks.GLOW_LICHEN)
                || state.is(Blocks.SEAGRASS) || state.is(Blocks.TALL_SEAGRASS);
    }
}
