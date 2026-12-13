package com.flameforge.essentialcraft5.item.ember;

import org.jetbrains.annotations.Nullable;

import java.util.ArrayList;
import java.util.Collection;
import java.util.Collections;
import java.util.EnumSet;
import java.util.List;
import java.util.Locale;
import java.util.Set;

import static com.flameforge.essentialcraft5.item.ember.EmberKind.ACIDIC;
import static com.flameforge.essentialcraft5.item.ember.EmberKind.CHAOS;
import static com.flameforge.essentialcraft5.item.ember.EmberKind.COMMON;
import static com.flameforge.essentialcraft5.item.ember.EmberKind.CORRUPTED;
import static com.flameforge.essentialcraft5.item.ember.EmberKind.CRYSTAL;
import static com.flameforge.essentialcraft5.item.ember.EmberKind.DIVINE;
import static com.flameforge.essentialcraft5.item.ember.EmberKind.FLAME;
import static com.flameforge.essentialcraft5.item.ember.EmberKind.MAGICAL;

// 原作三处笔误按本意修了：腐化余烬写成 "corruption"（翻译键是 embercorrupted，7 对全失效）、
// Greater Slow 对不上 Greater Slowness、Damage +11 超出 i < 11 的循环。伤害加成每对都算，原作用 contains，伤害值相同的两对只算一次。
public enum EmberEffect {

    SLOWNESS(false),
    GREATER_SLOWNESS(false),
    POISON(false),
    GREATER_POISON(false),
    DAMAGE_SELF(true),
    LIGHTNING(false),
    LIFESTEAL(true),
    GREATER_LIFESTEAL(true),
    WEAKNESS(false),
    STRENGTH(true),
    SPEED(true),
    GREATER_SPEED(true),
    GREATER_HUNGER(false),
    CORROSION(false),
    DISPEL(false);

    public static final int DURATION = 60;

    private final boolean self;

    EmberEffect(boolean self) {
        this.self = self;
    }

    public boolean self() {
        return self;
    }

    public String translationKey() {
        return "tooltip.essentialcraft5.ember_effect." + name().toLowerCase(Locale.ROOT);
    }

    public record Combo(EmberKind a, EmberKind b, int damage, Set<EmberEffect> effects) {

        public Combo {
            effects = effects.isEmpty() ? Collections.emptySet() : Collections.unmodifiableSet(EnumSet.copyOf(effects));
        }

        public boolean isEmpty() {
            return damage == 0 && effects.isEmpty();
        }
    }

    // 顺序照原作，按 EmberKind 的序号两两配对；神圣 + 魔力、神圣 + 燃烧原作没有效果，补成驱散、腐蚀
    public static final List<Combo> COMBOS = List.of(
            combo(ACIDIC, CHAOS, 4),
            combo(ACIDIC, COMMON, 2),
            combo(ACIDIC, CORRUPTED, 0, SLOWNESS),
            combo(ACIDIC, CRYSTAL, 6),
            combo(ACIDIC, DIVINE, 0, POISON),
            combo(ACIDIC, MAGICAL, 0, GREATER_POISON),
            combo(ACIDIC, FLAME, 8),
            combo(CHAOS, COMMON, 7, DAMAGE_SELF),
            combo(CHAOS, CORRUPTED, 0, GREATER_SLOWNESS),
            combo(CHAOS, CRYSTAL, 5),
            combo(CHAOS, DIVINE, 0, LIGHTNING),
            combo(CHAOS, MAGICAL, 6),
            combo(CHAOS, FLAME, 4),
            combo(COMMON, CORRUPTED, 0, WEAKNESS),
            combo(COMMON, CRYSTAL, 3),
            combo(COMMON, DIVINE, 0, STRENGTH),
            combo(COMMON, MAGICAL, 0, SPEED),
            combo(COMMON, FLAME, 11),
            combo(CORRUPTED, CRYSTAL, 0, LIFESTEAL),
            combo(CORRUPTED, DIVINE, 0, DAMAGE_SELF, GREATER_HUNGER),
            combo(CORRUPTED, MAGICAL, 0, GREATER_LIFESTEAL),
            combo(CORRUPTED, FLAME, 5),
            combo(CRYSTAL, DIVINE, 9),
            combo(CRYSTAL, MAGICAL, 7),
            combo(CRYSTAL, FLAME, 0, GREATER_SPEED),
            combo(DIVINE, MAGICAL, 0, DISPEL),
            combo(DIVINE, FLAME, 0, CORROSION),
            combo(MAGICAL, FLAME, 6));

    private static Combo combo(EmberKind a, EmberKind b, int damage, EmberEffect... effects) {
        Set<EmberEffect> set = effects.length == 0 ? EnumSet.noneOf(EmberEffect.class) : EnumSet.of(effects[0], effects);
        return new Combo(a, b, damage, set);
    }

    @Nullable
    public static Combo combo(EmberKind x, EmberKind y) {
        if (x == y) {
            return null;
        }
        EmberKind a = x.ordinal() < y.ordinal() ? x : y;
        EmberKind b = a == x ? y : x;
        for (Combo combo : COMBOS) {
            if (combo.a == a && combo.b == b) {
                return combo;
            }
        }
        return null;
    }

    public static List<Combo> combosOf(Collection<EmberKind> kinds) {
        Set<EmberKind> set = kinds.isEmpty() ? EnumSet.noneOf(EmberKind.class) : EnumSet.copyOf(kinds);
        List<Combo> out = new ArrayList<>(6);
        for (Combo combo : COMBOS) {
            if (set.contains(combo.a) && set.contains(combo.b)) {
                out.add(combo);
            }
        }
        return out;
    }
}
