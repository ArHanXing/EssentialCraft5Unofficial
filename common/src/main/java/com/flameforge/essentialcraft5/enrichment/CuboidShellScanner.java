package com.flameforge.essentialcraft5.enrichment;

import com.flameforge.essentialcraft5.structure.StructureResult;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.SectionPos;
import net.minecraft.world.level.ChunkPos;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.chunk.LevelChunk;
import net.minecraft.world.level.levelgen.structure.BoundingBox;
import org.jetbrains.annotations.Nullable;

import java.util.function.Predicate;

// 原作沿 x、z 走到头再从四角上下走，是个没有上限的 while 循环，沿途还会加载区块，控制器不在底层那条棱上时经常找不到结构。
// 做不到的：控制器所在面和外面的外壳方块在同一平面连成一片时找不出面的边界；内部的外壳方块会干扰找面，可能把仓判小。
// 只读已完全加载的区块，直接取 LevelChunk，不走 Level.getBlockState（那会在主线程上等区块加载）；碰到没加载的给 UNKNOWN。
// 32×32×32 的外壳一次约读 6 千格，调用方要节流（富集仓控制器标脏后最快 20 tick 一次，平时 200 tick 一次）
public final class CuboidShellScanner {

    public enum Failure {
        /** 找不到一个以起点所在面为一面的长方体（起点不在外壳上，或者面和外面的外壳方块连成一片） */
        NO_SHELL,
        SIZE,
        GAP,
        /** 外壳上的某格被 {@link Visitor} 拒绝（富集仓：第二个控制器） */
        REJECTED
    }

    public record Result(StructureResult status, @Nullable BoundingBox box, @Nullable Failure failure, @Nullable BlockPos failurePos) {
        public boolean matches() {
            return status == StructureResult.MATCH;
        }
    }

    // 每个候选长方体开始核对前调一次 reset，只有 MATCH 那一轮的统计有效
    public interface Visitor {
        void reset();

        // pos 是可变坐标，要留着就 pos.immutable()
        boolean accept(BlockPos pos, BlockState state);
    }

    public static final Visitor NO_VISITOR = new Visitor() {
        @Override
        public void reset() {
        }

        @Override
        public boolean accept(BlockPos pos, BlockState state) {
            return true;
        }
    };

    private static final Direction.Axis[] NORMALS = {Direction.Axis.Y, Direction.Axis.X, Direction.Axis.Z};
    private static final Direction.AxisDirection[] SIDES = {Direction.AxisDirection.POSITIVE, Direction.AxisDirection.NEGATIVE};

    private static final int LOADED_NOT_CASING = 0;
    private static final int CASING = 1;
    private static final int UNLOADED = -1;

    private CuboidShellScanner() {
    }

    // 只能在服务端主线程调：getChunkNow 在别的线程恒返回 null，结果会是 UNKNOWN。
    // minSize 至少按 3 算（要有内部），maxSize 小于 minSize 时按 minSize 算
    public static Result scan(Level level, BlockPos origin, Predicate<BlockState> casing, int minSize, int maxSize, Visitor visitor) {
        int min = Math.max(3, minSize);
        int max = Math.max(min, maxSize);
        Reader reader = new Reader(level, casing);

        int originTest = reader.test(origin);
        if (originTest == UNLOADED) {
            return new Result(StructureResult.UNKNOWN, null, null, null);
        }
        if (originTest == LOADED_NOT_CASING) {
            return new Result(StructureResult.MISMATCH, null, Failure.GAP, origin.immutable());
        }

        // neg[a] / pos[a] 是沿轴 a 往负 / 正方向连续的外壳格数，不含起点
        int[] neg = new int[3];
        int[] pos = new int[3];
        for (Direction.Axis axis : Direction.Axis.values()) {
            int n = walk(reader, origin, Direction.fromAxisAndDirection(axis, Direction.AxisDirection.NEGATIVE), max);
            int p = walk(reader, origin, Direction.fromAxisAndDirection(axis, Direction.AxisDirection.POSITIVE), max);
            if (n == UNLOADED || p == UNLOADED) {
                return new Result(StructureResult.UNKNOWN, null, null, null);
            }
            neg[axis.ordinal()] = n;
            pos[axis.ordinal()] = p;
        }

        Failures failures = new Failures();
        boolean unknown = false;
        for (Direction.Axis normal : NORMALS) {
            Direction.Axis u = firstOther(normal);
            Direction.Axis v = secondOther(normal);
            int uLen = neg[u.ordinal()] + pos[u.ordinal()] + 1;
            int vLen = neg[v.ordinal()] + pos[v.ordinal()] + 1;
            if (uLen < min || vLen < min) {
                // 起点不在法向为 normal 的面上（或者面太窄，没法和「不在面上」区分）
                continue;
            }
            if (uLen > max || vLen > max) {
                failures.add(Failure.SIZE, null);
                continue;
            }
            BlockPos[] corners = new BlockPos[4];
            for (int i = 0; i < 4; i++) {
                int du = (i & 1) == 0 ? -neg[u.ordinal()] : pos[u.ordinal()];
                int dv = (i & 2) == 0 ? -neg[v.ordinal()] : pos[v.ordinal()];
                corners[i] = offset(origin, u, du, v, dv);
            }
            for (Direction.AxisDirection side : SIDES) {
                Direction toward = Direction.fromAxisAndDirection(normal, side);
                int reach = max - 1;
                boolean cornerUnknown = false;
                for (BlockPos corner : corners) {
                    int w = walk(reader, corner, toward, max - 1);
                    if (w == UNLOADED) {
                        cornerUnknown = true;
                        break;
                    }
                    reach = Math.min(reach, w);
                }
                if (cornerUnknown) {
                    unknown = true;
                    continue;
                }
                if (reach < min - 1) {
                    continue;
                }
                // 对面是第一层整个截面都是外壳方块的平面
                int far = -1;
                boolean faceUnknown = false;
                for (int k = min - 1; k <= reach; k++) {
                    int t = fullFace(reader, corners[0], u, uLen, v, vLen, toward, k);
                    if (t == UNLOADED) {
                        faceUnknown = true;
                        break;
                    }
                    if (t == CASING) {
                        far = k;
                        break;
                    }
                }
                if (faceUnknown) {
                    unknown = true;
                    continue;
                }
                if (far < 0) {
                    // 四条棱都走到了上限还没有对面：多半是这个方向超长了
                    failures.add(reach >= max - 1 ? Failure.SIZE : Failure.NO_SHELL, null);
                    continue;
                }
                BlockPos farCorner = corners[3].relative(toward, far);
                // 收边：去掉 u、v 两端垫着的外壳方块层（仓底下的地板、贴着的墙）
                BoundingBox box = trimPadding(reader, BoundingBox.fromCorners(corners[0], farCorner), normal, origin, min);
                visitor.reset();
                Result verified = verify(reader, box, visitor);
                if (verified.matches()) {
                    return verified;
                }
                if (verified.status() == StructureResult.UNKNOWN) {
                    unknown = true;
                } else {
                    failures.add(verified.failure(), verified.failurePos());
                }
            }
        }
        if (unknown) {
            return new Result(StructureResult.UNKNOWN, null, null, null);
        }
        return new Result(StructureResult.MISMATCH, null, failures.failure, failures.pos);
    }

    // 没加载的格子跳过，最后没有确定的不符就是 UNKNOWN
    public static Result verify(Level level, BoundingBox box, Predicate<BlockState> casing, Visitor visitor) {
        visitor.reset();
        return verify(new Reader(level, casing), box, visitor);
    }

    private static Result verify(Reader reader, BoundingBox box, Visitor visitor) {
        BlockPos.MutableBlockPos cursor = new BlockPos.MutableBlockPos();
        boolean unknown = false;
        for (int y = box.minY(); y <= box.maxY(); y++) {
            boolean yEdge = y == box.minY() || y == box.maxY();
            for (int z = box.minZ(); z <= box.maxZ(); z++) {
                boolean fullRow = yEdge || z == box.minZ() || z == box.maxZ();
                int step = fullRow ? 1 : Math.max(1, box.maxX() - box.minX());
                for (int x = box.minX(); x <= box.maxX(); x += step) {
                    cursor.set(x, y, z);
                    BlockState state = reader.state(cursor);
                    if (state == null) {
                        unknown = true;
                        continue;
                    }
                    if (!reader.casing.test(state)) {
                        return new Result(StructureResult.MISMATCH, null, Failure.GAP, cursor.immutable());
                    }
                    if (!visitor.accept(cursor, state)) {
                        return new Result(StructureResult.MISMATCH, null, Failure.REJECTED, cursor.immutable());
                    }
                }
            }
        }
        return unknown ? new Result(StructureResult.UNKNOWN, null, null, null) : new Result(StructureResult.MATCH, box, null, null);
    }

    // 法向那两面不动：近面过起点，对面本来就是从里往外找到的第一层整层。
    // 只返回 box 的子集，新的端面已确认是整层外壳方块，所以 box 能通过核对时收过的也一定能通过
    private static BoundingBox trimPadding(Reader reader, BoundingBox box, Direction.Axis normal, BlockPos origin, int min) {
        int[] lo = {box.minX(), box.minY(), box.minZ()};
        int[] hi = {box.maxX(), box.maxY(), box.maxZ()};
        boolean trimmed = false;
        for (Direction.Axis axis : Direction.Axis.values()) {
            if (axis == normal) {
                continue;
            }
            int a = axis.ordinal();
            int o = axis.choose(origin.getX(), origin.getY(), origin.getZ());
            int n = paddingLayers(reader, lo, hi, axis, true, min);
            // 收完起点要还在盒子里（起点在垫层里是说不通的形状，照旧不收）
            if (n > 0 && lo[a] + n <= o) {
                lo[a] += n;
                trimmed = true;
            }
            n = paddingLayers(reader, lo, hi, axis, false, min);
            if (n > 0 && hi[a] - n >= o) {
                hi[a] -= n;
                trimmed = true;
            }
        }
        return trimmed ? new BoundingBox(lo[0], lo[1], lo[2], hi[0], hi[1], hi[2]) : box;
    }

    // 从端面往里连续 n 层整层外壳方块、n ≥ 2、第 n+1 层确定不是整层时才收 n-1 层；收完边长不能少于 min。
    // 碰到没加载的区块也不收：这时区块整列没加载，核对外壳时同样会碰到，结果是 UNKNOWN
    private static int paddingLayers(Reader reader, int[] lo, int[] hi, Direction.Axis axis, boolean fromMin, int min) {
        int a = axis.ordinal();
        int maxTrim = hi[a] - lo[a] + 1 - min;
        if (maxTrim < 1) {
            return 0;
        }
        int start = fromMin ? lo[a] : hi[a];
        int step = fromMin ? 1 : -1;
        // 先查第 2 层：空心的仓第 2 层有内部的空气，一般一两格就排除了，端面本身都不用读
        if (layer(reader, lo, hi, axis, start + step) != CASING || layer(reader, lo, hi, axis, start) != CASING) {
            return 0;
        }
        for (int n = 2; n - 1 <= maxTrim; n++) {
            int t = layer(reader, lo, hi, axis, start + step * n);
            if (t == UNLOADED) {
                return 0;
            }
            if (t == LOADED_NOT_CASING) {
                return n - 1;
            }
        }
        // 整层一直连到收不动的地方（实心的仓，或者垫得太厚）：不收
        return 0;
    }

    private static int layer(Reader reader, int[] lo, int[] hi, Direction.Axis axis, int coord) {
        Direction.Axis u = firstOther(axis);
        Direction.Axis v = secondOther(axis);
        int[] corner = lo.clone();
        corner[axis.ordinal()] = coord;
        return fullFace(reader, new BlockPos(corner[0], corner[1], corner[2]),
                u, hi[u.ordinal()] - lo[u.ordinal()] + 1, v, hi[v.ordinal()] - lo[v.ordinal()] + 1,
                Direction.fromAxisAndDirection(axis, Direction.AxisDirection.POSITIVE), 0);
    }

    // 先查紧挨着角的内侧那格：墙中间的层那一格是内部，一般是空气，一下就能排除
    private static int fullFace(Reader reader, BlockPos corner, Direction.Axis u, int uLen, Direction.Axis v, int vLen,
                                Direction toward, int k) {
        BlockPos base = corner.relative(toward, k);
        int quick = reader.test(offset(base, u, 1, v, 1));
        if (quick == LOADED_NOT_CASING) {
            return LOADED_NOT_CASING;
        }
        boolean unknown = quick == UNLOADED;
        BlockPos.MutableBlockPos cursor = new BlockPos.MutableBlockPos();
        for (int i = 0; i < uLen; i++) {
            for (int j = 0; j < vLen; j++) {
                cursor.set(base);
                cursor.move(Direction.fromAxisAndDirection(u, Direction.AxisDirection.POSITIVE), i);
                cursor.move(Direction.fromAxisAndDirection(v, Direction.AxisDirection.POSITIVE), j);
                int t = reader.test(cursor);
                if (t == LOADED_NOT_CASING) {
                    return LOADED_NOT_CASING;
                }
                if (t == UNLOADED) {
                    unknown = true;
                }
            }
        }
        return unknown ? UNLOADED : CASING;
    }

    private static int walk(Reader reader, BlockPos start, Direction dir, int limit) {
        BlockPos.MutableBlockPos cursor = start.mutable();
        for (int i = 1; i <= limit; i++) {
            cursor.move(dir);
            int t = reader.test(cursor);
            if (t == UNLOADED) {
                return UNLOADED;
            }
            if (t == LOADED_NOT_CASING) {
                return i - 1;
            }
        }
        return limit;
    }

    private static BlockPos offset(BlockPos pos, Direction.Axis a, int da, Direction.Axis b, int db) {
        return pos.relative(Direction.fromAxisAndDirection(a, Direction.AxisDirection.POSITIVE), da)
                .relative(Direction.fromAxisAndDirection(b, Direction.AxisDirection.POSITIVE), db);
    }

    private static Direction.Axis firstOther(Direction.Axis axis) {
        return axis == Direction.Axis.X ? Direction.Axis.Y : Direction.Axis.X;
    }

    private static Direction.Axis secondOther(Direction.Axis axis) {
        return axis == Direction.Axis.Z ? Direction.Axis.Y : Direction.Axis.Z;
    }

    private static final class Failures {
        Failure failure = Failure.NO_SHELL;
        @Nullable
        BlockPos pos;
        int rank = -1;

        void add(Failure f, @Nullable BlockPos at) {
            int r = switch (f) {
                case GAP, REJECTED -> 2;
                case SIZE -> 1;
                case NO_SHELL -> 0;
            };
            if (r > rank) {
                rank = r;
                failure = f;
                pos = at;
            }
        }
    }

    private static final class Reader {
        final Level level;
        final Predicate<BlockState> casing;
        private long chunkKey = Long.MIN_VALUE;
        @Nullable
        private LevelChunk chunk;

        Reader(Level level, Predicate<BlockState> casing) {
            this.level = level;
            this.casing = casing;
        }

        @Nullable
        BlockState state(BlockPos pos) {
            if (level.isOutsideBuildHeight(pos)) {
                return Blocks.AIR.defaultBlockState();
            }
            int cx = SectionPos.blockToSectionCoord(pos.getX());
            int cz = SectionPos.blockToSectionCoord(pos.getZ());
            long key = ChunkPos.asLong(cx, cz);
            if (key != chunkKey) {
                chunk = level.getChunkSource().getChunkNow(cx, cz);
                chunkKey = key;
            }
            return chunk == null ? null : chunk.getBlockState(pos);
        }

        int test(BlockPos pos) {
            BlockState state = state(pos);
            if (state == null) {
                return UNLOADED;
            }
            return casing.test(state) ? CASING : LOADED_NOT_CASING;
        }
    }
}
