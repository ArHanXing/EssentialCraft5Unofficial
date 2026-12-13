package com.flameforge.essentialcraft5.worldgen.hoanna;

import net.minecraft.core.BlockPos;
import net.minecraft.tags.BlockTags;
import net.minecraft.util.Mth;
import net.minecraft.world.level.BlockGetter;
import net.minecraft.world.level.WorldGenLevel;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.FallingBlock;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.levelgen.structure.BoundingBox;

import java.util.Collection;
import java.util.LinkedHashSet;
import java.util.Set;
import java.util.function.Predicate;

// 不用爆炸：原作每镇约 650~1 300 次爆炸、约 1 秒 CPU，结果取决于区块生成顺序，还会炸进并强行生成邻区块。
// 每一格自己决定挖不挖，只看这一格和四邻、世界坐标、坑的参数，随机用 posHash；只写 chunkBox，所以分区块挖 = 一次挖完。
// 挨着流体的不挖（免得水、岩浆流进来），上面压着沙、沙砾的不挖（免得悬空），带方块实体的、挖不动的不挖。
// 写空气用 UPDATE_CLIENTS | UPDATE_KNOWN_SHAPE，完整区块上不连带更新邻居，形状统一交给后处理，和生成时一致。
public final class StructureRuin {

    public static final float K_SOFT = 0.6F;
    public static final float K_STONE = 0.35F;
    public static final float K_HARD = 0.2F;
    public static final float SOFT_BELOW = 1.5F;
    public static final float STONE_BELOW = 7F;
    public static final float HARD_BELOW = 20F;
    public static final float JITTER_MIN = 0.85F;
    public static final float JITTER_SPAN = 0.3F;

    public static final long CRATER_SALT = 0x6A09E667F3BCC909L;
    public static final long DECAY_SALT = 0xBB67AE8584CAA73BL;

    private static final int FLAGS = Block.UPDATE_CLIENTS | Block.UPDATE_KNOWN_SHAPE;
    private static final BlockState AIR = Blocks.AIR.defaultBlockState();

    private StructureRuin() {
    }

    @FunctionalInterface
    public interface DecayChance {
        float chance(BlockState state);
    }

    // 超过 K_SOFT 的按 K_SOFT 算：craterBounds 按 K_SOFT 算范围，再大会挖出包围盒、坑在区块边上被截断
    @FunctionalInterface
    public interface CraterFactor {
        float factor(BlockState state);
    }

    // 低于 seaLevel 的不挖，坑底碰不到海面以下，不会挖出悬空的水
    public static int carveCrater(WorldGenLevel level, BoundingBox chunkBox, BlockPos center, float radius, long seed, int seaLevel) {
        return carveCrater(level, chunkBox, center, radius, seed, seaLevel, StructureRuin::hardnessFactor);
    }

    // floorY 和 factor 只能看方块、不看位置，分块挖才等于整块挖
    public static int carveCrater(WorldGenLevel level, BoundingBox chunkBox, BlockPos center, float radius, long seed, int floorY, CraterFactor factor) {
        if (!(radius > 0F)) {
            return 0;
        }
        float maxR = maxCraterRadius(radius);
        float maxR2 = maxR * maxR;
        int reach = craterReach(radius);
        float shell2 = (maxR + 1F) * (maxR + 1F);
        int cx = center.getX();
        int cy = center.getY();
        int cz = center.getZ();
        int minX = Math.max(chunkBox.minX(), cx - reach);
        int maxX = Math.min(chunkBox.maxX(), cx + reach);
        int minZ = Math.max(chunkBox.minZ(), cz - reach);
        int maxZ = Math.min(chunkBox.maxZ(), cz + reach);
        int top = Math.min(cy + reach, level.getMaxBuildHeight() - 1);
        int bottom = Math.max(Math.max(cy - reach, floorY), level.getMinBuildHeight());
        if (minX > maxX || minZ > maxZ || bottom > top) {
            return 0;
        }
        long salted = seed ^ CRATER_SALT;
        BlockPos.MutableBlockPos pos = new BlockPos.MutableBlockPos();
        BlockPos.MutableBlockPos probe = new BlockPos.MutableBlockPos();
        Set<BlockPos> updates = new LinkedHashSet<>();
        int carved = 0;
        for (int x = minX; x <= maxX; x++) {
            int dx = x - cx;
            for (int z = minZ; z <= maxZ; z++) {
                int dz = z - cz;
                int horizontal2 = dx * dx + dz * dz;
                if (horizontal2 > shell2) {
                    continue;
                }
                BlockState above = level.getBlockState(pos.set(x, top + 1, z));
                boolean aboveCarved = false;
                int highestCarved = Integer.MIN_VALUE;
                // 抖动按列取（同一列上下用同一个系数）：同种方块越往下离球心越远越不挖，坑是碗形，不会挖出「上面一层草皮盖着、下面掏空」的夹层
                float jitter = JITTER_MIN + JITTER_SPAN * HoannaStructurePiece.unit(HoannaStructurePiece.posHash(x, 0, z, salted));
                for (int y = top; y >= bottom; y--) {
                    int dy = y - cy;
                    float d2 = horizontal2 + dy * dy;
                    pos.set(x, y, z);
                    BlockState state = level.getBlockState(pos);
                    boolean carve = false;
                    if (d2 <= maxR2 && isRuinable(level, pos, state)) {
                        float k = Math.min(K_SOFT, factor.factor(state));
                        if (k > 0F) {
                            float effective = radius * k * jitter;
                            carve = d2 <= effective * effective
                                    && !(above.getBlock() instanceof FallingBlock && !aboveCarved)
                                    && !touchesFluid(level, probe, x, y, z);
                        }
                    }
                    boolean inside = chunkBox.isInside(pos);
                    if (carve) {
                        if (inside) {
                            level.setBlock(pos, AIR, FLAGS);
                            carved++;
                        }
                        if (highestCarved == Integer.MIN_VALUE) {
                            highestCarved = y;
                        }
                    } else if (inside && d2 <= shell2 && HoannaStructurePiece.needsShapeUpdate(state)) {
                        updates.add(pos.immutable());
                    }
                    above = state;
                    aboveCarved = carve;
                }
                queueAboveHighest(level, chunkBox, pos, x, highestCarved, z, updates);
            }
        }
        for (BlockPos update : updates) {
            HoannaStructurePiece.requestShapeUpdate(level, update);
        }
        return carved;
    }

    public static float maxCraterRadius(float radius) {
        return radius * K_SOFT * (JITTER_MIN + JITTER_SPAN);
    }

    public static int craterReach(float radius) {
        return Mth.ceil(maxCraterRadius(radius)) + 1;
    }

    // 放弹坑的拼件包围盒必须用它：只有和包围盒相交的区块才调 postProcess，包围盒小了坑会在区块边上被截断
    public static BoundingBox craterBounds(BlockPos center, float radius) {
        int reach = craterReach(radius);
        return new BoundingBox(center.getX() - reach, center.getY() - reach, center.getZ() - reach,
                center.getX() + reach, center.getY() + reach, center.getZ() + reach);
    }

    // 只按方块本身的抗爆值分档、不看位置和爆炸源，分区块挖的结果才一样
    public static float hardnessFactor(BlockState state) {
        if (!state.getFluidState().isEmpty()) {
            return 0F;
        }
        float resistance = state.getBlock().getExplosionResistance();
        if (resistance < SOFT_BELOW) {
            return K_SOFT;
        }
        if (resistance < STONE_BELOW) {
            return K_STONE;
        }
        if (resistance < HARD_BELOW) {
            return K_HARD;
        }
        return 0F;
    }

    // 不用 postProcess 的 random：跨区块要一致，也不能受同一区块里别的拼件抽了几次随机影响
    public static int decay(WorldGenLevel level, BoundingBox chunkBox, BoundingBox region, long seed, DecayChance chance) {
        int minX = Math.max(region.minX(), chunkBox.minX());
        int maxX = Math.min(region.maxX(), chunkBox.maxX());
        int minZ = Math.max(region.minZ(), chunkBox.minZ());
        int maxZ = Math.min(region.maxZ(), chunkBox.maxZ());
        int top = Math.min(region.maxY(), level.getMaxBuildHeight() - 1);
        int bottom = Math.max(region.minY(), level.getMinBuildHeight());
        if (minX > maxX || minZ > maxZ || bottom > top) {
            return 0;
        }
        long salted = seed ^ DECAY_SALT;
        BlockPos.MutableBlockPos pos = new BlockPos.MutableBlockPos();
        BlockPos.MutableBlockPos probe = new BlockPos.MutableBlockPos();
        Set<BlockPos> updates = new LinkedHashSet<>();
        int removed = 0;
        for (int x = minX; x <= maxX; x++) {
            for (int z = minZ; z <= maxZ; z++) {
                BlockState above = level.getBlockState(pos.set(x, top + 1, z));
                boolean aboveRemoved = false;
                int highestRemoved = Integer.MIN_VALUE;
                for (int y = top; y >= bottom; y--) {
                    pos.set(x, y, z);
                    BlockState state = level.getBlockState(pos);
                    boolean remove = false;
                    if (isRuinable(level, pos, state)) {
                        float p = chance.chance(state);
                        remove = p > 0F
                                && HoannaStructurePiece.unit(HoannaStructurePiece.posHash(x, y, z, salted)) < p
                                && !(above.getBlock() instanceof FallingBlock && !aboveRemoved)
                                && !touchesFluid(level, probe, x, y, z);
                    }
                    boolean inside = chunkBox.isInside(pos);
                    if (remove) {
                        if (inside) {
                            level.setBlock(pos, AIR, FLAGS);
                            removed++;
                        }
                        if (highestRemoved == Integer.MIN_VALUE) {
                            highestRemoved = y;
                        }
                    } else if (inside && HoannaStructurePiece.needsShapeUpdate(state)) {
                        updates.add(pos.immutable());
                    }
                    above = state;
                    aboveRemoved = remove;
                }
                queueAboveHighest(level, chunkBox, pos, x, highestRemoved, z, updates);
            }
        }
        for (BlockPos update : updates) {
            HoannaStructurePiece.requestShapeUpdate(level, update);
        }
        return removed;
    }

    public static int decay(WorldGenLevel level, BoundingBox chunkBox, BoundingBox region, float chance, long seed, Predicate<BlockState> target) {
        return decay(level, chunkBox, region, seed, state -> target.test(state) ? chance : 0F);
    }

    public static boolean isRuinable(BlockGetter level, BlockPos pos, BlockState state) {
        return !state.isAir()
                && !state.hasBlockEntity()
                && state.getFluidState().isEmpty()
                && !state.is(BlockTags.FEATURES_CANNOT_REPLACE)
                && state.getDestroySpeed(level, pos) >= 0F;
    }

    private static boolean touchesFluid(BlockGetter level, BlockPos.MutableBlockPos probe, int x, int y, int z) {
        return !level.getFluidState(probe.set(x, y + 1, z)).isEmpty()
                || !level.getFluidState(probe.set(x + 1, y, z)).isEmpty()
                || !level.getFluidState(probe.set(x - 1, y, z)).isEmpty()
                || !level.getFluidState(probe.set(x, y, z + 1)).isEmpty()
                || !level.getFluidState(probe.set(x, y, z - 1)).isEmpty();
    }

    private static void queueAboveHighest(WorldGenLevel level, BoundingBox chunkBox, BlockPos.MutableBlockPos pos, int x, int highest, int z,
                                          Collection<BlockPos> updates) {
        if (highest == Integer.MIN_VALUE) {
            return;
        }
        pos.set(x, highest + 1, z);
        if (chunkBox.isInside(pos) && !level.getBlockState(pos).isAir()) {
            updates.add(pos.immutable());
        }
    }
}
