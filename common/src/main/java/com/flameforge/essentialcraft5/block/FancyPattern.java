package com.flameforge.essentialcraft5.block;

// 顺序照原作 meta 0~15，也是创造栏里的顺序；合成树和产量见 tools/gen/fancy_recipes.py
public enum FancyPattern {

    ANCIENT_TILE("ancient_tile"),
    BIG_TILE("big_tile"),
    BRICK("brick"),
    FANCY_TILE("fancy_tile"),
    PRESSURED_TILE("pressured_tile"),
    SMALL_TILES("small_tiles"),
    TEMPLE("temple"),
    TILES("tiles"),
    FUTURISTIC_TILE("futuristic_tile"),
    MACHINE("machine"),
    RUNIC("runic"),
    NETHER_STAR("nether_star"),
    PLATE("plate"),
    PACKED_PLATE("packed_plate"),
    DOUBLE_PLATE("double_plate"),
    GEM("gem");

    private final String id;

    FancyPattern(String id) {
        this.id = id;
    }

    public String id() {
        return id;
    }

    public String overlayTexture() {
        return "block/fancyblocks/overlay/overlay_" + id.replace("_", "");
    }
}
