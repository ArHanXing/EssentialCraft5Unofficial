package com.flameforge.essentialcraft5.item;

import org.jetbrains.annotations.Nullable;

public enum BuilderShape {
    POINTS("points", 0, 0),
    PLANE("plane", 5, 5),
    LINE("line", 1, 8),
    WALL("wall", 5, 4),
    FACE("face", 0, 0);

    private static final BuilderShape[] VALUES = values();

    private final String id;
    private final int defaultWidth;
    private final int defaultLength;

    BuilderShape(String id, int defaultWidth, int defaultLength) {
        this.id = id;
        this.defaultWidth = defaultWidth;
        this.defaultLength = defaultLength;
    }

    public String id() {
        return id;
    }

    public int defaultWidth() {
        return defaultWidth;
    }

    public int defaultLength() {
        return defaultLength;
    }

    public boolean sized() {
        return this != POINTS;
    }

    public boolean resizable() {
        return this == PLANE || this == LINE || this == WALL;
    }

    /**
     * 用不用远距离瞄准（{@link BuilderAim}，瞄准距离等于施工距离）：铺面、竖墙、沿面用，范围都长在点中处附近，远处也看得清铺到哪。
     * 直线不用：它从锚点沿玩家自己的朝向往前延伸，本意是从脚下或眼前的方块往前修桥、铺路；锚点挪到几十格外，整条线都朝远离玩家的方向伸出去，
     * 看不清终点在哪，所以直线照旧只认原版交互距离内点中的方块，点不中就铺脚下。
     */
    public boolean longAim() {
        return this == PLANE || this == WALL || this == FACE;
    }

    public BuilderShape next() {
        return VALUES[(ordinal() + 1) % VALUES.length];
    }

    @Nullable
    public static BuilderShape byId(String id) {
        for (BuilderShape shape : VALUES) {
            if (shape.id.equals(id)) {
                return shape;
            }
        }
        return null;
    }

    public static BuilderShape byOrdinal(int ordinal) {
        return ordinal >= 0 && ordinal < VALUES.length ? VALUES[ordinal] : POINTS;
    }
}
