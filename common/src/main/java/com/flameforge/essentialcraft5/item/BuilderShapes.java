package com.flameforge.essentialcraft5.item;

import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.util.Mth;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.level.levelgen.structure.BoundingBox;
import org.jetbrains.annotations.Nullable;

import java.util.Arrays;

// 两端共用：客户端画虚影、算「要放」，服务端开工时用自己的数据重算一遍，格子和顺序两边要一样。
// 长沿延伸方向、宽横向（玩家朝向顺时针转 90° 是右）；偶数宽多出的一格放右边，以点中格为中心的偶数长多出的一格放前方。
// 顺序先按层，再按离锚点的切比雪夫距离一圈圈往外，再按欧氏距离平方，最后按沿长、沿宽坐标，两端才算得出同一个顺序。
// 清除、替换点中方块时起点是点中的那格本身，不然圈到的是那一面外侧的空气；没点中时和填充一样铺脚下一层。
public final class BuilderShapes {

    private BuilderShapes() {
    }

    public record Hit(BlockPos pos, Direction face) {
    }

    public record Size(int width, int length) {
    }

    public static Size clamp(int width, int length, int maxSide, int maxVolume) {
        int side = Math.max(1, maxSide);
        int w = Mth.clamp(width, 1, side);
        int l = Mth.clamp(length, 1, side);
        int volume = Math.max(1, maxVolume);
        if ((long) w * l > volume) {
            l = Math.max(1, volume / w);
            if ((long) w * l > volume) {
                w = volume;
                l = 1;
            }
        }
        return new Size(w, l);
    }

    public static BlockPos feetAnchor(Player player) {
        BlockPos column = player.blockPosition();
        int y = player.onGround() ? player.getOnPos().getY() : Mth.floor(player.getY()) - 1;
        return new BlockPos(column.getX(), y, column.getZ());
    }

    public static BuilderArea area(BuilderShape shape, Size size, Direction facing, @Nullable Hit hit, BlockPos feet) {
        return area(shape, size, facing, hit, feet, false);
    }

    public static BuilderArea area(BuilderShape shape, Size size, Direction facing, @Nullable Hit hit, BlockPos feet, boolean inPlace) {
        if (!shape.resizable()) {
            throw new IllegalArgumentException("这个形状不按尺寸算范围：" + shape);
        }
        if (shape == BuilderShape.WALL) {
            return wall(size, facing, hit, feet, inPlace);
        }
        Direction forward = facing.getAxis().isHorizontal() ? facing : Direction.NORTH;
        // 走到这里的只有铺面和直线：清除、替换下两者点中方块时都从点中的那格本身起
        boolean onHit = inPlace;
        BlockPos anchor;
        Direction along;
        boolean centered;
        if (hit == null) {
            anchor = feet;
            along = forward;
            centered = false;
        } else if (hit.face() == Direction.UP || hit.face() == Direction.DOWN) {
            anchor = onHit ? hit.pos() : hit.pos().relative(hit.face());
            along = forward;
            centered = shape == BuilderShape.PLANE;
        } else {
            anchor = onHit ? hit.pos() : hit.pos().relative(hit.face());
            // 填充沿法线往外铺；清除、替换从点中格起往里（方块那边）长，不然往外那几排全是空气，全部替换在空气里就成了往外铺
            along = shape == BuilderShape.PLANE ? (onHit ? hit.face().getOpposite() : hit.face()) : forward;
            centered = false;
        }
        return build(anchor, along, centered, size.width(), size.length());
    }

    static BuilderArea build(BlockPos anchor, Direction along, boolean centered, int width, int length) {
        Direction right = along.getClockWise();
        int aMin = centered ? -((length - 1) / 2) : 0;
        int aMax = aMin + length - 1;
        int bMin = -((width - 1) / 2);
        int bMax = bMin + width - 1;
        int count = width * length;
        long[] keys = new long[count];
        long[] cells = new long[count];
        int n = 0;
        for (int a = aMin; a <= aMax; a++) {
            for (int b = bMin; b <= bMax; b++) {
                int ring = Math.max(Math.abs(a), Math.abs(b));
                int dist = a * a + b * b;
                // 排序键：圈（≤ 255）、距离平方（< 2^17）、沿长坐标、沿宽坐标（各偏移到非负，< 2^9）
                keys[n] = ((long) ring << 40) | ((long) dist << 18) | ((long) (a + 256) << 9) | (b + 256);
                cells[n] = anchor.offset(along.getStepX() * a + right.getStepX() * b, 0, along.getStepZ() * a + right.getStepZ() * b).asLong();
                n++;
            }
        }
        Integer[] boxed = new Integer[count];
        for (int i = 0; i < count; i++) {
            boxed[i] = i;
        }
        Arrays.sort(boxed, (x, y) -> Long.compare(keys[x], keys[y]));
        long[] sorted = new long[count];
        int minX = Integer.MAX_VALUE;
        int minZ = Integer.MAX_VALUE;
        int maxX = Integer.MIN_VALUE;
        int maxZ = Integer.MIN_VALUE;
        for (int i = 0; i < count; i++) {
            sorted[i] = cells[boxed[i]];
            BlockPos pos = BlockPos.of(sorted[i]);
            minX = Math.min(minX, pos.getX());
            minZ = Math.min(minZ, pos.getZ());
            maxX = Math.max(maxX, pos.getX());
            maxZ = Math.max(maxZ, pos.getZ());
        }
        BoundingBox box = new BoundingBox(minX, anchor.getY(), minZ, maxX, anchor.getY(), maxZ);
        return new BuilderArea(box, anchor, sorted);
    }

    public static BuilderArea wall(Size size, Direction facing, @Nullable Hit hit, BlockPos feet) {
        return wall(size, facing, hit, feet, false);
    }

    public static BuilderArea wall(Size size, Direction facing, @Nullable Hit hit, BlockPos feet, boolean inPlace) {
        Direction forward = facing.getAxis().isHorizontal() ? facing : Direction.NORTH;
        if (inPlace && hit != null && hit.face().getAxis().isHorizontal()) {
            // 清除、替换点中侧面：横向沿点中的那一面展开（当作正对着它），斜着看墙时也不会横穿点中格、切到墙后面的方块
            forward = hit.face().getOpposite();
        }
        Direction right = forward.getClockWise();
        int width = size.width();
        int height = size.length();
        BlockPos anchor;
        int step;
        if (hit == null) {
            anchor = feet.above().relative(forward);
            step = 1;
        } else if (hit.face() == Direction.DOWN) {
            anchor = inPlace ? hit.pos() : hit.pos().below();
            step = -1;
        } else {
            anchor = inPlace ? hit.pos() : hit.pos().relative(hit.face());
            step = 1;
        }
        int bMin = -((width - 1) / 2);
        long[] cells = new long[width * height];
        int n = 0;
        for (int dy = 0; dy < height; dy++) {
            for (int b = bMin; b < bMin + width; b++) {
                cells[n++] = anchor.offset(right.getStepX() * b, dy * step, right.getStepZ() * b).asLong();
            }
        }
        return ordered(anchor, cells);
    }

    static BuilderArea ordered(BlockPos anchor, long[] cells) {
        int count = cells.length;
        int[] ys = new int[count];
        int[] rings = new int[count];
        int[] dists = new int[count];
        int[] xs = new int[count];
        int[] zs = new int[count];
        int minX = Integer.MAX_VALUE;
        int minY = Integer.MAX_VALUE;
        int minZ = Integer.MAX_VALUE;
        int maxX = Integer.MIN_VALUE;
        int maxY = Integer.MIN_VALUE;
        int maxZ = Integer.MIN_VALUE;
        for (int i = 0; i < count; i++) {
            int x = BlockPos.getX(cells[i]);
            int y = BlockPos.getY(cells[i]);
            int z = BlockPos.getZ(cells[i]);
            int dx = x - anchor.getX();
            int dz = z - anchor.getZ();
            xs[i] = x;
            ys[i] = y;
            zs[i] = z;
            rings[i] = Math.max(Math.abs(dx), Math.abs(dz));
            dists[i] = dx * dx + dz * dz;
            minX = Math.min(minX, x);
            minY = Math.min(minY, y);
            minZ = Math.min(minZ, z);
            maxX = Math.max(maxX, x);
            maxY = Math.max(maxY, y);
            maxZ = Math.max(maxZ, z);
        }
        Integer[] order = new Integer[count];
        for (int i = 0; i < count; i++) {
            order[i] = i;
        }
        Arrays.sort(order, (p, q) -> {
            int c = Integer.compare(ys[p], ys[q]);
            if (c == 0) {
                c = Integer.compare(rings[p], rings[q]);
            }
            if (c == 0) {
                c = Integer.compare(dists[p], dists[q]);
            }
            if (c == 0) {
                c = Integer.compare(xs[p], xs[q]);
            }
            return c != 0 ? c : Integer.compare(zs[p], zs[q]);
        });
        long[] sorted = new long[count];
        for (int i = 0; i < count; i++) {
            sorted[i] = cells[order[i]];
        }
        BoundingBox box = count == 0 ? new BoundingBox(anchor) : new BoundingBox(minX, minY, minZ, maxX, maxY, maxZ);
        return new BuilderArea(box, anchor, sorted);
    }
}
