package com.flameforge.essentialcraft5.worldgen.hoanna.vault;

import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.util.Mth;
import net.minecraft.world.level.levelgen.structure.BoundingBox;

import java.util.ArrayList;
import java.util.List;

// 朝向固定，不旋转、不镜像；谜题方块靠这些偏移常量互相找，不存坐标、不扫方块。
// 上线后偏移不能改，已经生成的宝库是按旧偏移摆的。
public final class VaultLayout {

    // 深度 = 地面 − 56：尽量留在海平面 − 10 以上，少和矿井穿插
    public static final int MIN_DEPTH = 8;
    public static final int MAX_DEPTH = 20;
    public static final int DEPTH_BASE = 56;
    public static final int ANTE_OFFSET = -3;
    public static final int ANTE_HALF = 5;
    public static final int ANTE_HEIGHT = 7;
    public static final int PEDESTAL_DISTANCE = 3;
    public static final BlockPos CORE_FROM_KEYHOLE = new BlockPos(0, 0, -10);
    public static final BlockPos DOOR_FROM_CORE = new BlockPos(0, 0, 4);
    public static final int CHAMBER_NORTH = -14;
    public static final int CHAMBER_SOUTH = -6;
    public static final int CHAMBER_HALF = 4;
    public static final int CHAMBER_HEIGHT = 6;
    public static final int ALCOVE_DEPTH = 2;
    public static final int STELE_HEIGHT = 5;
    public static final int STELE_DZ = 4;
    public static final int STELE_TO_CORE_DX = ANTE_OFFSET;
    public static final int STELE_TO_CORE_DZ = ANTE_OFFSET + CORE_FROM_KEYHOLE.getZ() - STELE_DZ;
    public static final int STELE_PROBE_DEPTH = MAX_DEPTH + 1;
    public static final int PLATFORM_FILL = 5;
    public static final int SHAFT_CLEAR = 3;
    public static final int MAX_SPAN = 24;

    // 顺时针从南边那格开始，相邻两格只差一个水平方向
    private static final int[][] RING = {{0, 1}, {-1, 1}, {-1, 0}, {-1, -1}, {0, -1}, {1, -1}, {1, 0}, {1, 1}};

    private VaultLayout() {
    }

    public static int depthFor(int ground) {
        return Mth.clamp(ground - DEPTH_BASE, MIN_DEPTH, MAX_DEPTH);
    }

    // 超平坦之类的浅世界里前厅地板不低于 minBuildY + 1，深度会小于 8
    public static Plan plan(int ox, int ground, int oz, int minBuildY) {
        int floor = Math.max(ground - depthFor(ground), minBuildY + 1);
        return new Plan(ox, ground, oz, floor);
    }

    public static int[] ringCell(int step) {
        return RING[Math.floorMod(step, RING.length)];
    }

    public static Direction stairFacing(int step) {
        if (step <= 0) {
            return Direction.SOUTH;
        }
        int[] here = ringCell(step);
        int[] prev = ringCell(step - 1);
        return Direction.fromDelta(prev[0] - here[0], 0, prev[1] - here[1]);
    }

    public record Plan(int ox, int ground, int oz, int floorY) {

        public int cx() {
            return ox + ANTE_OFFSET;
        }

        public int cz() {
            return oz + ANTE_OFFSET;
        }

        public int depth() {
            return ground - floorY;
        }

        public int stairSteps() {
            return Math.max(1, ground - 1 - floorY);
        }

        public BlockPos keyhole() {
            return new BlockPos(cx(), floorY + 1, cz());
        }

        public BlockPos pedestal(Direction side) {
            return keyhole().relative(side, PEDESTAL_DISTANCE);
        }

        public BlockPos core() {
            return keyhole().offset(CORE_FROM_KEYHOLE);
        }

        public BlockPos stele(int i) {
            return new BlockPos(ox, ground + i, oz + STELE_DZ);
        }

        public List<BlockPos> doorCells() {
            return VaultLayout.doorCells(core());
        }

        public BoundingBox antechamberBox() {
            return new BoundingBox(cx() - ANTE_HALF, floorY, cz() - ANTE_HALF, cx() + ANTE_HALF, floorY + ANTE_HEIGHT - 1, cz() + ANTE_HALF);
        }

        public BoundingBox antechamberInterior() {
            return VaultLayout.antechamberInterior(keyhole());
        }

        public BoundingBox chamberBox() {
            return new BoundingBox(cx() - CHAMBER_HALF - ALCOVE_DEPTH, floorY, cz() + CHAMBER_NORTH,
                    cx() + CHAMBER_HALF + ALCOVE_DEPTH, floorY + CHAMBER_HEIGHT - 1, cz() + CHAMBER_SOUTH);
        }

        public BoundingBox chamberInterior() {
            return VaultLayout.chamberInterior(core());
        }

        public BoundingBox shaftBox() {
            return new BoundingBox(ox - 2, floorY + 1, oz - 2, ox + 2, ground + SHAFT_CLEAR, oz + 2);
        }

        public BoundingBox steleBox() {
            return new BoundingBox(ox - 1, ground - 1 - PLATFORM_FILL, oz + STELE_DZ - 1, ox + 1, ground + STELE_HEIGHT - 1, oz + STELE_DZ + 1);
        }

        public BoundingBox bounds() {
            BoundingBox box = antechamberBox();
            box.encapsulate(chamberBox());
            box.encapsulate(shaftBox());
            box.encapsulate(steleBox());
            return box;
        }
    }

    public static List<BlockPos> doorCells(BlockPos core) {
        BlockPos base = core.offset(DOOR_FROM_CORE);
        List<BlockPos> cells = new ArrayList<>(9);
        for (int dy = 0; dy < 3; dy++) {
            for (int dx = -1; dx <= 1; dx++) {
                cells.add(base.offset(dx, dy, 0));
            }
        }
        return cells;
    }

    public static List<BlockPos> coreCandidatesFromSeal(BlockPos seal) {
        List<BlockPos> cells = new ArrayList<>(9);
        for (int dy = 0; dy < 3; dy++) {
            for (int dx = -1; dx <= 1; dx++) {
                cells.add(seal.offset(-dx, -dy, 0).subtract(DOOR_FROM_CORE));
            }
        }
        return cells;
    }

    public static BoundingBox antechamberInterior(BlockPos keyhole) {
        int r = ANTE_HALF - 1;
        return new BoundingBox(keyhole.getX() - r, keyhole.getY(), keyhole.getZ() - r, keyhole.getX() + r, keyhole.getY() + ANTE_HEIGHT - 3, keyhole.getZ() + r);
    }

    public static BoundingBox chamberInterior(BlockPos core) {
        int r = CHAMBER_HALF - 1;
        return new BoundingBox(core.getX() - r, core.getY(), core.getZ() - r, core.getX() + r, core.getY() + CHAMBER_HEIGHT - 3, core.getZ() + r);
    }
}
