package com.flameforge.essentialcraft5.item;

import net.minecraft.core.BlockPos;
import net.minecraft.world.level.levelgen.structure.BoundingBox;
import org.jetbrains.annotations.Nullable;

// 两点形状不另存格子，照 BuilderSelection#cellAt 现算；别的形状开工时排一次序存成 long 数组。
// 存的是放置类用的从下往上，跨几层的范围另备一份从上往下给清除类，层内先后不变。
public final class BuilderArea {

    private final BoundingBox box;
    private final BlockPos anchor;
    @Nullable
    private final long[] cells;
    @Nullable
    private final long[] topDown;

    BuilderArea(BoundingBox box, BlockPos anchor, @Nullable long[] cells) {
        this.box = box;
        this.anchor = anchor;
        this.cells = cells;
        this.topDown = cells == null || box.minY() == box.maxY() ? cells : topDown(cells);
    }

    public static BuilderArea box(BoundingBox box) {
        return new BuilderArea(box, new BlockPos(box.minX(), box.minY(), box.minZ()), null);
    }

    public BoundingBox box() {
        return box;
    }

    public BlockPos anchor() {
        return anchor;
    }

    public int size() {
        return cells == null ? BuilderSelection.cellCount(box) : cells.length;
    }

    public BlockPos cellAt(int index, boolean bottomUp) {
        if (cells == null) {
            return BuilderSelection.cellAt(box, index, bottomUp);
        }
        return BlockPos.of(bottomUp ? cells[index] : topDown[index]);
    }

    public boolean isBox() {
        return cells == null;
    }

    @Nullable
    public long[] cells(boolean bottomUp) {
        if (cells == null) {
            return null;
        }
        return (bottomUp ? cells : topDown).clone();
    }

    private static long[] topDown(long[] sorted) {
        int n = sorted.length;
        long[] out = new long[n];
        int i = 0;
        // 输入里同一层是连着的一段：从最后一段（最高层）起依次搬到输出前面
        int[] starts = new int[n + 1];
        int layers = 0;
        while (i < n) {
            starts[layers++] = i;
            int y = BlockPos.getY(sorted[i]);
            while (i < n && BlockPos.getY(sorted[i]) == y) {
                i++;
            }
        }
        starts[layers] = n;
        int at = 0;
        for (int layer = layers - 1; layer >= 0; layer--) {
            int from = starts[layer];
            int to = starts[layer + 1];
            System.arraycopy(sorted, from, out, at, to - from);
            at += to - from;
        }
        return out;
    }
}
