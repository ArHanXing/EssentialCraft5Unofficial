package com.flameforge.essentialcraft5.ley;

import net.minecraft.core.BlockPos;
import net.minecraft.world.level.BlockGetter;
import net.minecraft.world.level.LevelAccessor;
import net.minecraft.world.level.block.state.BlockState;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;
import java.util.PriorityQueue;
import java.util.function.Predicate;

// 客户端分刻用 Cursor、GameTest 在服务端直接调 collect，两边同一份代码。
// ClientLevel.hasChunk 恒为 true，所以要问区块源；没加载的那一列整列跳过，不触发加载。
public final class LeyScan {

    private LeyScan() {
    }

    public static List<BlockPos> collect(BlockGetter level, BlockPos center, int radius, Predicate<BlockState> match, int max) {
        Cursor cursor = new Cursor(center, radius, max, match);
        cursor.step(level, Integer.MAX_VALUE);
        List<BlockPos> positions = new ArrayList<>();
        for (Hit hit : cursor.results()) {
            positions.add(hit.pos());
        }
        return positions;
    }

    public record Hit(BlockPos pos, BlockState state, int distSq) {
    }

    // 一样近按 x、y、z 排，结果和遍历顺序无关
    private static final Comparator<Hit> NEAREST_FIRST = Comparator.comparingInt(Hit::distSq)
            .thenComparingInt(hit -> hit.pos().getX())
            .thenComparingInt(hit -> hit.pos().getY())
            .thenComparingInt(hit -> hit.pos().getZ());

    // 只保留 max 格，远的先出堆，内存和半径无关
    public static final class Cursor {
        private final BlockPos center;
        private final int radius;
        private final int side;
        private final long total;
        private final int max;
        private final Predicate<BlockState> match;
        private final PriorityQueue<Hit> heap;
        private final BlockPos.MutableBlockPos cursor = new BlockPos.MutableBlockPos();
        private long index;
        private long column = -1;
        private boolean columnLoaded;

        public Cursor(BlockPos center, int radius, int max, Predicate<BlockState> match) {
            this.center = center.immutable();
            this.radius = Math.max(0, radius);
            this.side = 2 * this.radius + 1;
            this.total = (long) side * side * side;
            this.max = Math.max(1, max);
            this.match = match;
            this.heap = new PriorityQueue<>(this.max + 1, NEAREST_FIRST.reversed());
        }

        public BlockPos center() {
            return center;
        }

        public boolean done() {
            return index >= total;
        }

        // 跳过的未加载列、建筑高度以外的格子也算进 budget，开销按格子数封顶
        public int step(BlockGetter level, int budget) {
            int walked = 0;
            while (index < total && walked < budget) {
                long col = index / side;
                int dy = (int) (index % side) - radius;
                int dx = (int) (col / side) - radius;
                int dz = (int) (col % side) - radius;
                index++;
                walked++;
                int x = center.getX() + dx;
                int y = center.getY() + dy;
                int z = center.getZ() + dz;
                if (col != column) {
                    column = col;
                    columnLoaded = !(level instanceof LevelAccessor accessor) || accessor.getChunkSource().hasChunk(x >> 4, z >> 4);
                }
                if (!columnLoaded || level.isOutsideBuildHeight(y)) {
                    continue;
                }
                BlockState state = level.getBlockState(cursor.set(x, y, z));
                if (state.isAir() || !match.test(state)) {
                    continue;
                }
                heap.add(new Hit(cursor.immutable(), state, dx * dx + dy * dy + dz * dz));
                if (heap.size() > max) {
                    heap.poll();
                }
            }
            return walked;
        }

        public List<Hit> results() {
            List<Hit> hits = new ArrayList<>(heap);
            hits.sort(NEAREST_FIRST);
            return hits;
        }
    }
}
