package com.flameforge.essentialcraft5.item;

import com.flameforge.essentialcraft5.util.ECLevels;
import it.unimi.dsi.fastutil.longs.Long2ObjectOpenHashMap;
import it.unimi.dsi.fastutil.longs.LongArrayFIFOQueue;
import it.unimi.dsi.fastutil.longs.LongArrayList;
import it.unimi.dsi.fastutil.longs.LongOpenHashSet;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.border.WorldBorder;
import org.jetbrains.annotations.Nullable;

// 「露在外面」是那一面外侧那格可替换、且不是同一种方块；同种按方块种类比，不比状态。
// 往四周连时，q 同种但被盖住或是别的实心方块就看上一级 q + n，q 是空格看下一级 q − n，顺着地形一级级的台阶也能连成一片。
// 到了 limit 就停，保留广度优先先找到的、离起点近的那些；读世界只经 Reader，不为测量加载区块。
public final class BuilderSurface {

    // 四个方向各读那一格、它外侧那格、台阶外侧那格
    public static final int MAX_READS_PER_NODE = 12;

    private BuilderSurface() {
    }

    @FunctionalInterface
    public interface Reader {
        @Nullable
        BlockState read(BlockPos pos);
    }

    public static Reader reader(Level level) {
        WorldBorder border = level.getWorldBorder();
        return pos -> level.isOutsideBuildHeight(pos) || !border.isWithinBounds(pos) || !ECLevels.isFullyLoaded(level, pos)
                ? null : level.getBlockState(pos);
    }

    public static int radius(int maxSide) {
        return Math.max(0, (maxSide - 1) / 2);
    }

    public static boolean open(BlockState outer, Block block) {
        return outer.canBeReplaced() && !outer.is(block);
    }

    public static Scan scanAll(Reader reader, BlockPos start, Direction face, int limit, int radius) {
        Scan scan = new Scan(start, face, limit, radius);
        scan.step(reader, Integer.MAX_VALUE);
        return scan;
    }

    public static final class Scan {
        private final BlockPos start;
        private final Direction face;
        private final int limit;
        private final int radius;
        @Nullable
        private Block block;
        private final Long2ObjectOpenHashMap<BlockState> seen = new Long2ObjectOpenHashMap<>();
        private final LongOpenHashSet queued = new LongOpenHashSet();
        private final LongArrayFIFOQueue queue = new LongArrayFIFOQueue();
        private final LongArrayList found = new LongArrayList();
        private final Direction[] around;
        private int reads;
        private boolean begun;
        private boolean done;
        private boolean invalid;
        private boolean capped;

        public Scan(BlockPos start, Direction face, int limit, int radius) {
            this.start = start.immutable();
            this.face = face;
            this.limit = Math.max(1, limit);
            this.radius = Math.max(0, radius);
            Direction[] dirs = new Direction[4];
            int n = 0;
            for (Direction d : Direction.values()) {
                if (d.getAxis() != face.getAxis()) {
                    dirs[n++] = d;
                }
            }
            this.around = dirs;
        }

        // 至少扫一个点，budget 比 MAX_READS_PER_NODE 小也会往前走
        public boolean step(Reader reader, int budget) {
            if (done) {
                return true;
            }
            int before = reads;
            if (!begun) {
                begun = true;
                BlockState state = read(reader, start);
                if (state == null || state.isAir() || state.liquid()) {
                    return finish(true);
                }
                block = state.getBlock();
                BlockState outer = read(reader, start.relative(face));
                if (outer == null || !open(outer, block)) {
                    return finish(true);
                }
                enqueue(start);
            }
            while (!queue.isEmpty()) {
                if (reads > before && (long) reads - before + MAX_READS_PER_NODE > budget) {
                    return false;
                }
                expand(reader, BlockPos.of(queue.dequeueLong()));
                if (capped) {
                    break;
                }
            }
            return finish(false);
        }

        private boolean finish(boolean bad) {
            done = true;
            invalid = bad;
            queue.clear();
            return true;
        }

        private void expand(Reader reader, BlockPos p) {
            for (Direction d : around) {
                BlockPos q = p.relative(d);
                if (!inRange(q) || queued.contains(q.asLong())) {
                    continue;
                }
                BlockState qs = read(reader, q);
                if (qs == null) {
                    continue;
                }
                if (qs.is(block)) {
                    BlockState qo = read(reader, q.relative(face));
                    if (qo != null && open(qo, block)) {
                        enqueue(q);
                        if (capped) {
                            return;
                        }
                        continue;
                    }
                    candidate(reader, q.relative(face));
                } else if (open(qs, block)) {
                    candidate(reader, q.relative(face.getOpposite()));
                } else {
                    candidate(reader, q.relative(face));
                }
                if (capped) {
                    return;
                }
            }
        }

        private void candidate(Reader reader, BlockPos c) {
            if (!inRange(c) || queued.contains(c.asLong())) {
                return;
            }
            BlockState cs = read(reader, c);
            if (cs == null || !cs.is(block)) {
                return;
            }
            BlockState co = read(reader, c.relative(face));
            if (co != null && open(co, block)) {
                enqueue(c);
            }
        }

        private void enqueue(BlockPos pos) {
            long key = pos.asLong();
            if (queued.contains(key)) {
                return;
            }
            if (found.size() >= limit) {
                capped = true;
                return;
            }
            queued.add(key);
            queue.enqueue(key);
            found.add(key);
        }

        private boolean inRange(BlockPos pos) {
            return Math.abs(pos.getX() - start.getX()) <= radius && Math.abs(pos.getY() - start.getY()) <= radius
                    && Math.abs(pos.getZ() - start.getZ()) <= radius;
        }

        @Nullable
        private BlockState read(Reader reader, BlockPos pos) {
            long key = pos.asLong();
            if (seen.containsKey(key)) {
                return seen.get(key);
            }
            reads++;
            BlockState state = reader.read(pos);
            seen.put(key, state);
            return state;
        }

        public boolean done() {
            return done;
        }

        public boolean invalid() {
            return invalid;
        }

        public boolean capped() {
            return capped;
        }

        public int found() {
            return found.size();
        }

        public int reads() {
            return reads;
        }

        public int limit() {
            return limit;
        }

        public BlockPos start() {
            return start;
        }

        public Direction face() {
            return face;
        }

        @Nullable
        public Block block() {
            return block;
        }

        public BuilderArea area() {
            return area(false);
        }

        // 连不连、上限、截断都和模式无关，两种结果格数一样
        public BuilderArea area(boolean inPlace) {
            long[] cells = new long[found.size()];
            for (int i = 0; i < cells.length; i++) {
                cells[i] = inPlace ? found.getLong(i) : BlockPos.of(found.getLong(i)).relative(face).asLong();
            }
            return BuilderShapes.ordered(inPlace ? start : start.relative(face), cells);
        }
    }
}
