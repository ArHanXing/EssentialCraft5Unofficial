package com.flameforge.essentialcraft5.client.screen;

import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;

// 纯函数，不碰客户端类，GameTest 直接测
public final class BuilderBlueprint {

    public static final int MIN_CELL = 2;
    public static final int MAX_CELL = 12;
    public static final int GAP_FROM = 4;

    public static final byte EMPTY = 0;
    public static final byte BLOCKED = 1;
    public static final byte TODO = 2;
    public static final byte SHORT = 3;
    public static final byte PLACE = 4;
    public static final byte BREAK = 5;
    public static final byte BROKEN = 6;

    private static final int[] PRIORITY = {0, 1, 2, 3, 2, 4, 4};

    private BuilderBlueprint() {
    }

    public record Grid(int cols, int rows, byte[] kinds, int[] colours, boolean frontView) {

        public byte kind(int col, int row) {
            return kinds[row * cols + col];
        }

        public int colour(int col, int row) {
            return colours[row * cols + col];
        }

        public int count(byte kind) {
            int n = 0;
            for (byte k : kinds) {
                if (k == kind) {
                    n++;
                }
            }
            return n;
        }
    }

    public record Fit(int k, int cols, int rows, int cell, int gap, int x, int y) {

        public int width() {
            return cols * cell;
        }

        public int height() {
            return rows * cell;
        }
    }

    public static Fit fit(int srcCols, int srcRows, int x, int y, int w, int h) {
        if (srcCols <= 0 || srcRows <= 0 || w < MIN_CELL || h < MIN_CELL) {
            return new Fit(1, 0, 0, 0, 0, x, y);
        }
        int k = Math.max(1, Math.max(ceilDiv(srcCols * MIN_CELL, w), ceilDiv(srcRows * MIN_CELL, h)));
        while (true) {
            int cols = ceilDiv(srcCols, k);
            int rows = ceilDiv(srcRows, k);
            int cell = Math.min(MAX_CELL, Math.min(w / cols, h / rows));
            if (cell >= MIN_CELL) {
                int gap = cell >= GAP_FROM ? 1 : 0;
                return new Fit(k, cols, rows, cell, gap, x + (w - cols * cell) / 2, y + (h - rows * cell) / 2);
            }
            k++;
        }
    }

    public static Grid project(long[] cells, byte[] kinds, int[] colours, int n, Direction facing) {
        if (n <= 0) {
            return new Grid(0, 0, new byte[0], new int[0], false);
        }
        int minX = Integer.MAX_VALUE;
        int minY = Integer.MAX_VALUE;
        int minZ = Integer.MAX_VALUE;
        int maxX = Integer.MIN_VALUE;
        int maxY = Integer.MIN_VALUE;
        int maxZ = Integer.MIN_VALUE;
        for (int i = 0; i < n; i++) {
            long p = cells[i];
            int x = BlockPos.getX(p);
            int y = BlockPos.getY(p);
            int z = BlockPos.getZ(p);
            minX = Math.min(minX, x);
            maxX = Math.max(maxX, x);
            minY = Math.min(minY, y);
            maxY = Math.max(maxY, y);
            minZ = Math.min(minZ, z);
            maxZ = Math.max(maxZ, z);
        }
        int xs = maxX - minX + 1;
        int ys = maxY - minY + 1;
        int zs = maxZ - minZ + 1;
        Direction forward = facing.getAxis().isHorizontal() ? facing : Direction.NORTH;
        Direction right = forward.getClockWise();
        boolean front = ys > 1 && Math.min(xs, zs) == 1;
        int[] us = new int[n];
        int[] vs = new int[n];
        int minU = Integer.MAX_VALUE;
        int minV = Integer.MAX_VALUE;
        int maxU = Integer.MIN_VALUE;
        int maxV = Integer.MIN_VALUE;
        for (int i = 0; i < n; i++) {
            long p = cells[i];
            int x = BlockPos.getX(p);
            int y = BlockPos.getY(p);
            int z = BlockPos.getZ(p);
            int u;
            int v;
            if (front) {
                boolean alongX = xs >= zs;
                Direction axisDir = right.getAxis() == (alongX ? Direction.Axis.X : Direction.Axis.Z) ? right : forward;
                u = alongX ? x * axisDir.getStepX() : z * axisDir.getStepZ();
                v = -y;
            } else {
                u = x * right.getStepX() + z * right.getStepZ();
                v = -(x * forward.getStepX() + z * forward.getStepZ());
            }
            us[i] = u;
            vs[i] = v;
            minU = Math.min(minU, u);
            maxU = Math.max(maxU, u);
            minV = Math.min(minV, v);
            maxV = Math.max(maxV, v);
        }
        int cols = maxU - minU + 1;
        int rows = maxV - minV + 1;
        byte[] outKinds = new byte[cols * rows];
        int[] outColours = new int[cols * rows];
        for (int i = 0; i < n; i++) {
            int index = (vs[i] - minV) * cols + (us[i] - minU);
            byte kind = kinds[i];
            if (PRIORITY[kind] > PRIORITY[outKinds[index]]) {
                outKinds[index] = kind;
                outColours[index] = colours[i];
            }
        }
        return new Grid(cols, rows, outKinds, outColours, front);
    }

    public static Grid downsample(Grid grid, int k) {
        if (k <= 1 || grid.cols == 0) {
            return grid;
        }
        int cols = ceilDiv(grid.cols, k);
        int rows = ceilDiv(grid.rows, k);
        byte[] kinds = new byte[cols * rows];
        int[] colours = new int[cols * rows];
        for (int r = 0; r < grid.rows; r++) {
            for (int c = 0; c < grid.cols; c++) {
                byte kind = grid.kind(c, r);
                int index = (r / k) * cols + c / k;
                if (PRIORITY[kind] > PRIORITY[kinds[index]]) {
                    kinds[index] = kind;
                    colours[index] = grid.colour(c, r);
                }
            }
        }
        return new Grid(cols, rows, kinds, colours, grid.frontView);
    }

    public static Grid box(int w, int l, byte kind, int colour) {
        int cols = Math.max(1, w);
        int rows = Math.max(1, l);
        byte[] kinds = new byte[cols * rows];
        int[] colours = new int[cols * rows];
        java.util.Arrays.fill(kinds, kind);
        java.util.Arrays.fill(colours, colour);
        return new Grid(cols, rows, kinds, colours, false);
    }

    // 三个通道之差的和；石砖、苔石砖、裂纹石砖的地图色完全一样，深板岩和石头差 36
    public static final int NEAR_COLOUR = 60;
    public static final int SPREAD_STEP = 36;
    // 再往外，白色系、黑色系几种之间就看不出差别了
    private static final int SPREAD_MIN = 24;
    private static final int SPREAD_MAX = 236;

    public static int[] distinctColours(int[] base) {
        int n = base.length;
        int[] parent = new int[n];
        for (int i = 0; i < n; i++) {
            parent[i] = i;
        }
        for (int i = 0; i < n; i++) {
            for (int j = 0; j < i; j++) {
                if (near(base[i], base[j])) {
                    int a = root(parent, i);
                    int b = root(parent, j);
                    parent[Math.max(a, b)] = Math.min(a, b);
                }
            }
        }
        int[] out = base.clone();
        boolean[] done = new boolean[n];
        for (int i = 0; i < n; i++) {
            if (done[i]) {
                continue;
            }
            int g = root(parent, i);
            int members = 0;
            int sum = 0;
            for (int k = i; k < n; k++) {
                if (root(parent, k) == g) {
                    members++;
                    sum += luma(base[k]);
                }
            }
            if (members <= 1) {
                done[i] = true;
                continue;
            }
            float step = Math.min(SPREAD_STEP, (SPREAD_MAX - SPREAD_MIN) / (float) (members - 1));
            float half = step * (members - 1) / 2F;
            float centre = Math.max(SPREAD_MIN + half, Math.min(SPREAD_MAX - half, sum / (float) members));
            int rank = 0;
            for (int k = i; k < n; k++) {
                if (root(parent, k) == g) {
                    out[k] = towardLuma(base[k], centre - half + rank * step);
                    done[k] = true;
                    rank++;
                }
            }
        }
        return out;
    }

    private static int root(int[] parent, int i) {
        while (parent[i] != i) {
            i = parent[i];
        }
        return i;
    }

    private static int luma(int rgb) {
        return ((rgb >> 16 & 0xFF) * 299 + (rgb >> 8 & 0xFF) * 587 + (rgb & 0xFF) * 114) / 1000;
    }

    private static int towardLuma(int rgb, float target) {
        int l = luma(rgb);
        if (Math.abs(target - l) < 0.5F) {
            return rgb;
        }
        float t = target > l ? (target - l) / Math.max(1F, 255F - l) : (target - l) / Math.max(1F, l);
        return shade(rgb, t);
    }

    private static boolean near(int a, int b) {
        int d = Math.abs((a >> 16 & 0xFF) - (b >> 16 & 0xFF)) + Math.abs((a >> 8 & 0xFF) - (b >> 8 & 0xFF)) + Math.abs((a & 0xFF) - (b & 0xFF));
        return d <= NEAR_COLOUR;
    }

    private static int shade(int rgb, float t) {
        int out = 0;
        for (int shift = 16; shift >= 0; shift -= 8) {
            int c = rgb >> shift & 0xFF;
            int v = t >= 0 ? Math.round(c + (255 - c) * Math.min(1F, t)) : Math.round(c * Math.max(0F, 1F + t));
            out |= Math.max(0, Math.min(255, v)) << shift;
        }
        return out;
    }

    private static int ceilDiv(int a, int b) {
        return (a + b - 1) / b;
    }
}
