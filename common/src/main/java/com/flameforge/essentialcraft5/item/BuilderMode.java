package com.flameforge.essentialcraft5.item;

import net.minecraft.world.item.ItemStack;
import org.jetbrains.annotations.Nullable;

// 工作台里换模式的顺序同原作配方 magical_builder_0~4。原作 meta 2 / 3 叫「只替换选定方块 / 替换选定以外」，实际只把格子清成空气，所以名字改成「清除」。
// 原作清除时连液体格也发破坏事件、扣 250 MRU（拆不掉，白扣）；这里清除类模式碰到液体格直接跳过，连事件都不发。
public enum BuilderMode {
    FILL("fill"),
    CLEAR("clear"),
    CLEAR_MATCHING("clear_matching"),
    CLEAR_OTHERS("clear_others"),
    REPLACE_ALL("replace_all");

    // 同原作
    public static final int PLACE_COST = 25;
    // 同原作
    public static final int BREAK_COST = 250;
    // 同原作
    public static final int REPLACE_COST = 300;

    private static final BuilderMode[] VALUES = values();

    private final String id;

    BuilderMode(String id) {
        this.id = id;
    }

    public String id() {
        return id;
    }

    public BuilderMode next() {
        return VALUES[(ordinal() + 1) % VALUES.length];
    }

    public boolean needsBlock() {
        return this != CLEAR;
    }

    // 放方块的从下往上，下面的先放好，上面的才有地方立；其余从上往下，沙子、砂砾不会掉进下面已经清空的格子
    public boolean bottomUp() {
        return this == FILL || this == REPLACE_ALL;
    }

    public boolean inPlace() {
        return this != FILL;
    }

    public enum CellKind {
        AIR,
        LIQUID,
        PROTECTED,
        OTHER
    }

    public enum Action {
        SKIP,
        PLACE,
        BREAK,
        REPLACE
    }

    public Action decide(CellKind kind, boolean sameBlock) {
        return switch (kind) {
            case AIR -> this == FILL || this == REPLACE_ALL ? Action.PLACE : Action.SKIP;
            case LIQUID -> this == REPLACE_ALL ? Action.PLACE : Action.SKIP;
            case PROTECTED -> Action.SKIP;
            case OTHER -> {
                if (sameBlock) {
                    yield this == CLEAR || this == CLEAR_MATCHING ? Action.BREAK : Action.SKIP;
                }
                yield switch (this) {
                    case CLEAR, CLEAR_OTHERS -> Action.BREAK;
                    case REPLACE_ALL -> Action.REPLACE;
                    default -> Action.SKIP;
                };
            }
        };
    }

    @Nullable
    public static BuilderMode of(ItemStack stack) {
        return stack.getItem() instanceof MagicalBuilderItem builder ? builder.mode() : null;
    }
}
