package com.flameforge.essentialcraft5.worldgen.hoanna.vault;

import com.flameforge.essentialcraft5.block.FancyMaterial;
import com.flameforge.essentialcraft5.block.FancyPattern;
import com.flameforge.essentialcraft5.block.vault.VaultPedestalBlock;
import com.flameforge.essentialcraft5.block.vault.VaultSealBlock;
import com.flameforge.essentialcraft5.blockentity.VaultCoreBlockEntity;
import com.flameforge.essentialcraft5.registry.ECAlloys;
import com.flameforge.essentialcraft5.registry.ECDecorations;
import com.flameforge.essentialcraft5.registry.ECMaterials;
import com.flameforge.essentialcraft5.registry.ECSealedVault;
import com.flameforge.essentialcraft5.worldgen.hoanna.HoannaStructureBlocks;
import com.flameforge.essentialcraft5.worldgen.hoanna.HoannaStructurePiece;
import com.flameforge.essentialcraft5.worldgen.hoanna.StructureRuin;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.Tag;
import net.minecraft.util.RandomSource;
import net.minecraft.world.level.ChunkPos;
import net.minecraft.world.level.StructureManager;
import net.minecraft.world.level.WorldGenLevel;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.StairBlock;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.chunk.ChunkGenerator;
import net.minecraft.world.level.levelgen.structure.BoundingBox;
import net.minecraft.world.level.levelgen.structure.pieces.StructurePieceSerializationContext;
import net.minecraft.world.level.levelgen.structure.pieces.StructurePieceType;

// 同一区块里按加拼件的顺序写：前厅 → 井 → 宝库室 → 平台和碑；井和前厅在东南角重叠，前厅先挖空，井再摆台阶、在天花板上开口。
// NBT 上线后只能加键、不能改含义。谜题方块硬度 < 0，StructureRuin.isRuinable 本来就跳过，缺损碰不到。
public final class VaultPieces {

    public static final String TAG_PUZZLE = "ec5_puzzle";
    public static final float WALL_DECAY = 0.15F;

    static final BlockState AIR = Blocks.AIR.defaultBlockState();

    private VaultPieces() {
    }

    private abstract static class Base extends HoannaStructurePiece {

        Base(StructurePieceType type, int genDepth, BoundingBox box, long seed) {
            super(type, genDepth, box, seed);
        }

        Base(StructurePieceType type, CompoundTag tag) {
            super(type, tag);
        }

        protected final void put(WorldGenLevel level, BoundingBox chunkBox, BlockState state, int x, int y, int z) {
            if (chunkBox.isInside(x, y, z) && boundingBox.isInside(x, y, z)) {
                level.setBlock(new BlockPos(x, y, z), state, Block.UPDATE_CLIENTS);
            }
        }

        protected final void put(WorldGenLevel level, BoundingBox chunkBox, BlockState state, BlockPos pos) {
            put(level, chunkBox, state, pos.getX(), pos.getY(), pos.getZ());
        }

        protected final void decayWalls(WorldGenLevel level, BoundingBox chunkBox, BoundingBox region) {
            StructureRuin.decay(level, chunkBox, region, WALL_DECAY, seed(), VaultPieces::isWall);
        }
    }

    public static boolean isWall(BlockState state) {
        return state.is(ECMaterials.FORTIFIED_STONE.get()) || state.is(HoannaStructureBlocks.voidStone().getBlock());
    }

    static BlockState fortified() {
        return ECMaterials.FORTIFIED_STONE.get().defaultBlockState();
    }

    static BlockState plating() {
        return ECAlloys.MAGIC_PLATING.get().defaultBlockState();
    }

    static BlockState voidStone() {
        return HoannaStructureBlocks.voidStone();
    }

    static BlockState runic() {
        return ECDecorations.fancy(FancyMaterial.FORTIFIED_STONE, FancyPattern.RUNIC).get().defaultBlockState();
    }

    public static final class Stele extends Base {

        public Stele(int genDepth, BoundingBox box, long seed) {
            super(VaultStructures.VAULT_STELE.get(), genDepth, box, seed);
        }

        public Stele(CompoundTag tag) {
            super(VaultStructures.VAULT_STELE.get(), tag);
        }

        public static Stele of(VaultLayout.Plan plan, long seed) {
            Stele piece = new Stele(0, plan.steleBox(), seed);
            piece.setGroundY(plan.ground());
            return piece;
        }

        public BlockPos steleBase() {
            int ground = hasGround() ? groundY() : boundingBox.minY() + 1 + VaultLayout.PLATFORM_FILL;
            return new BlockPos(boundingBox.getCenter().getX(), ground, boundingBox.getCenter().getZ());
        }

        @Override
        public void postProcess(WorldGenLevel level, StructureManager structureManager, ChunkGenerator generator, RandomSource random,
                                BoundingBox chunkBox, ChunkPos chunkPos, BlockPos pivot) {
            BlockPos stele = steleBase();
            int ground = stele.getY();
            BlockState tile = runic();
            BlockState fill = fortified();
            BlockPos.MutableBlockPos pos = new BlockPos.MutableBlockPos();
            for (int x = stele.getX() - 1; x <= stele.getX() + 1; x++) {
                for (int z = stele.getZ() - 1; z <= stele.getZ() + 1; z++) {
                    put(level, chunkBox, tile, x, ground - 1, z);
                    for (int y = ground; y < ground + VaultLayout.STELE_HEIGHT; y++) {
                        put(level, chunkBox, AIR, x, y, z);
                    }
                    if (chunkBox.isInside(x, ground - 2, z)) {
                        pos.set(x, ground - 2, z);
                        for (int i = 0; i < VaultLayout.PLATFORM_FILL && canFillThrough(level.getBlockState(pos)); i++) {
                            put(level, chunkBox, fill, pos);
                            pos.move(Direction.DOWN);
                        }
                    }
                }
            }
            BlockState steleBlock = ECSealedVault.ELDER_STELE.get().defaultBlockState();
            for (int i = 0; i < VaultLayout.STELE_HEIGHT; i++) {
                put(level, chunkBox, steleBlock, stele.above(i));
            }
        }
    }

    public static final class Shaft extends Base {

        public Shaft(int genDepth, BoundingBox box, long seed) {
            super(VaultStructures.VAULT_SHAFT.get(), genDepth, box, seed);
        }

        public Shaft(CompoundTag tag) {
            super(VaultStructures.VAULT_SHAFT.get(), tag);
        }

        public static Shaft of(VaultLayout.Plan plan, long seed) {
            Shaft piece = new Shaft(1, plan.shaftBox(), seed);
            piece.setGroundY(plan.ground());
            return piece;
        }

        private int ground() {
            return hasGround() ? groundY() : boundingBox.maxY() - VaultLayout.SHAFT_CLEAR;
        }

        @Override
        public void postProcess(WorldGenLevel level, StructureManager structureManager, ChunkGenerator generator, RandomSource random,
                                BoundingBox chunkBox, ChunkPos chunkPos, BlockPos pivot) {
            int ox = boundingBox.getCenter().getX();
            int oz = boundingBox.getCenter().getZ();
            int ground = ground();
            int floor = boundingBox.minY() - 1;
            int ceiling = floor + VaultLayout.ANTE_HEIGHT - 1;
            BlockState wall = fortified();
            for (int y = ceiling; y <= boundingBox.maxY(); y++) {
                for (int dx = -2; dx <= 2; dx++) {
                    for (int dz = -2; dz <= 2; dz++) {
                        boolean rim = Math.abs(dx) == 2 || Math.abs(dz) == 2;
                        if (rim) {
                            if (y <= ground - 1) {
                                put(level, chunkBox, wall, ox + dx, y, oz + dz);
                            }
                        } else if (dx != 0 || dz != 0 || y >= ground) {
                            put(level, chunkBox, AIR, ox + dx, y, oz + dz);
                        }
                    }
                }
            }
            for (int dx = -1; dx <= 1; dx++) {
                for (int y = ground; y <= ground + 2; y++) {
                    put(level, chunkBox, AIR, ox + dx, y, oz + 2);
                }
            }
            for (int y = floor + 1; y <= ground - 1; y++) {
                put(level, chunkBox, wall, ox, y, oz);
            }
            decayWalls(level, chunkBox, new BoundingBox(ox - 2, ceiling + 1, oz - 2, ox + 2, Math.max(ceiling + 1, ground - 1), oz + 2));
            BlockState stairs = Blocks.DEEPSLATE_TILE_STAIRS.defaultBlockState();
            int steps = ground - 1 - floor;
            for (int i = 0; i < steps; i++) {
                int[] cell = VaultLayout.ringCell(i);
                put(level, chunkBox, stairs.setValue(StairBlock.FACING, VaultLayout.stairFacing(i)), ox + cell[0], ground - 1 - i, oz + cell[1]);
            }
        }
    }

    public static final class Antechamber extends Base {

        private final long puzzle;

        public Antechamber(int genDepth, BoundingBox box, long seed) {
            this(genDepth, box, seed, seed);
        }

        public Antechamber(int genDepth, BoundingBox box, long seed, long puzzle) {
            super(VaultStructures.VAULT_ANTECHAMBER.get(), genDepth, box, seed);
            this.puzzle = puzzle;
        }

        public Antechamber(CompoundTag tag) {
            super(VaultStructures.VAULT_ANTECHAMBER.get(), tag);
            this.puzzle = tag.contains(TAG_PUZZLE, Tag.TAG_LONG) ? tag.getLong(TAG_PUZZLE) : seed();
        }

        public static Antechamber of(VaultLayout.Plan plan, long seed, long puzzle) {
            return new Antechamber(1, plan.antechamberBox(), seed, puzzle);
        }

        public long puzzle() {
            return puzzle;
        }

        public BlockPos keyhole() {
            return new BlockPos(boundingBox.getCenter().getX(), boundingBox.minY() + 1, boundingBox.getCenter().getZ());
        }

        @Override
        protected void saveExtra(StructurePieceSerializationContext context, CompoundTag tag) {
            tag.putLong(TAG_PUZZLE, puzzle);
        }

        @Override
        public void postProcess(WorldGenLevel level, StructureManager structureManager, ChunkGenerator generator, RandomSource random,
                                BoundingBox chunkBox, ChunkPos chunkPos, BlockPos pivot) {
            BoundingBox b = boundingBox;
            BlockPos keyhole = keyhole();
            int cx = keyhole.getX();
            int cz = keyhole.getZ();
            int floor = b.minY();
            BlockState wall = fortified();
            BlockState plate = plating();
            BlockState ceiling = voidStone();
            for (int x = b.minX(); x <= b.maxX(); x++) {
                for (int z = b.minZ(); z <= b.maxZ(); z++) {
                    boolean side = x == b.minX() || x == b.maxX() || z == b.minZ() || z == b.maxZ();
                    for (int y = b.minY(); y <= b.maxY(); y++) {
                        BlockState state;
                        if (y == b.minY()) {
                            state = plate;
                        } else if (y == b.maxY()) {
                            state = ceiling;
                        } else if (side) {
                            boolean door = z == b.minZ() && Math.abs(x - cx) <= 1 && y <= floor + 3;
                            state = door ? AIR : wall;
                        } else {
                            state = AIR;
                        }
                        put(level, chunkBox, state, x, y, z);
                    }
                }
            }
            decayWalls(level, chunkBox, b);
            // 天花板的灯放西北，东南角是井口
            BlockState lamp = ECAlloys.ELEMENTAL_CRYSTAL_LAMP.get().defaultBlockState();
            put(level, chunkBox, lamp, b.minX(), floor + 3, cz);
            put(level, chunkBox, lamp, b.maxX(), floor + 3, cz);
            put(level, chunkBox, lamp, cx, floor + 3, b.maxZ());
            put(level, chunkBox, lamp, cx - 3, b.maxY(), cz - 3);
            put(level, chunkBox, ECSealedVault.VAULT_KEYHOLE.get().defaultBlockState(), keyhole);
            VaultPuzzle data = VaultPuzzle.of(puzzle);
            for (Direction side : Direction.Plane.HORIZONTAL) {
                BlockState pedestal = ECSealedVault.VAULT_PEDESTAL.get().defaultBlockState()
                        .setValue(VaultPedestalBlock.ELEMENT, data.elementAt(side));
                put(level, chunkBox, pedestal, keyhole.relative(side, VaultLayout.PEDESTAL_DISTANCE));
            }
        }
    }

    public static final class Chamber extends Base {

        private final long puzzle;

        public Chamber(int genDepth, BoundingBox box, long seed) {
            this(genDepth, box, seed, seed);
        }

        public Chamber(int genDepth, BoundingBox box, long seed, long puzzle) {
            super(VaultStructures.VAULT_CHAMBER.get(), genDepth, box, seed);
            this.puzzle = puzzle;
        }

        public Chamber(CompoundTag tag) {
            super(VaultStructures.VAULT_CHAMBER.get(), tag);
            this.puzzle = tag.contains(TAG_PUZZLE, Tag.TAG_LONG) ? tag.getLong(TAG_PUZZLE) : seed();
        }

        public static Chamber of(VaultLayout.Plan plan, long seed, long puzzle) {
            return new Chamber(2, plan.chamberBox(), seed, puzzle);
        }

        public long puzzle() {
            return puzzle;
        }

        public BlockPos core() {
            return new BlockPos(boundingBox.getCenter().getX(), boundingBox.minY() + 1, boundingBox.minZ() + VaultLayout.CHAMBER_HALF);
        }

        @Override
        protected void saveExtra(StructurePieceSerializationContext context, CompoundTag tag) {
            tag.putLong(TAG_PUZZLE, puzzle);
        }

        @Override
        public void postProcess(WorldGenLevel level, StructureManager structureManager, ChunkGenerator generator, RandomSource random,
                                BoundingBox chunkBox, ChunkPos chunkPos, BlockPos pivot) {
            BlockPos core = core();
            int cx = core.getX();
            int cz = core.getZ();
            int floor = boundingBox.minY();
            int top = floor + VaultLayout.CHAMBER_HEIGHT - 1;
            int half = VaultLayout.CHAMBER_HALF;
            BlockState wall = voidStone();
            BlockState plate = plating();
            BlockState pillar = fortified();
            for (int x = cx - half; x <= cx + half; x++) {
                for (int z = cz - half; z <= cz + half; z++) {
                    boolean side = Math.abs(x - cx) == half || Math.abs(z - cz) == half;
                    boolean corner = Math.abs(x - cx) == half - 1 && Math.abs(z - cz) == half - 1;
                    for (int y = floor; y <= top; y++) {
                        BlockState state;
                        if (y == floor) {
                            state = plate;
                        } else if (y == top || side) {
                            state = wall;
                        } else if (corner) {
                            state = pillar;
                        } else {
                            state = AIR;
                        }
                        put(level, chunkBox, state, x, y, z);
                    }
                }
            }
            for (int dir = -1; dir <= 1; dir += 2) {
                int wallX = cx + dir * half;
                int nicheX = cx + dir * (half + 1);
                int backX = cx + dir * (half + VaultLayout.ALCOVE_DEPTH);
                for (int z = cz - 2; z <= cz + 2; z++) {
                    for (int y = floor; y <= floor + 4; y++) {
                        boolean inner = Math.abs(z - cz) <= 1 && y > floor && y < floor + 4;
                        put(level, chunkBox, y == floor ? plate : inner ? AIR : wall, nicheX, y, z);
                        put(level, chunkBox, wall, backX, y, z);
                        if (inner) {
                            put(level, chunkBox, AIR, wallX, y, z);
                        }
                    }
                }
            }
            decayWalls(level, chunkBox, boundingBox);
            put(level, chunkBox, ECAlloys.FIRE_CRYSTAL_LAMP.get().defaultBlockState(), cx + half + 1, floor + 1, cz - 1);
            put(level, chunkBox, ECAlloys.EARTH_CRYSTAL_LAMP.get().defaultBlockState(), cx + half + 1, floor + 1, cz + 1);
            put(level, chunkBox, ECAlloys.WATER_CRYSTAL_LAMP.get().defaultBlockState(), cx - half - 1, floor + 1, cz - 1);
            put(level, chunkBox, ECAlloys.AIR_CRYSTAL_LAMP.get().defaultBlockState(), cx - half - 1, floor + 1, cz + 1);
            BlockState seal = ECSealedVault.VAULT_SEAL.get().defaultBlockState().setValue(VaultSealBlock.OPEN, false);
            for (BlockPos cell : VaultLayout.doorCells(core)) {
                put(level, chunkBox, seal, cell);
            }
            if (chunkBox.isInside(core)) {
                put(level, chunkBox, ECSealedVault.VAULT_CORE.get().defaultBlockState(), core);
                if (level.getBlockEntity(core) instanceof VaultCoreBlockEntity be) {
                    be.initPuzzle(VaultPuzzle.of(puzzle), puzzle);
                }
            }
        }
    }
}
