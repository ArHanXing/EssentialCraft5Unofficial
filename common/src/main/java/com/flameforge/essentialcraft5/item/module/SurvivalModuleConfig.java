package com.flameforge.essentialcraft5.item.module;

import com.flameforge.essentialcraft5.config.ECConfig;
import net.minecraftforge.common.ForgeConfigSpec;
import org.jetbrains.annotations.Nullable;

public final class SurvivalModuleConfig {

    // min_age_ticks：刚记下的那条多半就站在出事的地方
    public record Rewind(int secondsBack, int minAgeTicks, int cooldownTicks, int mruCost, int matrixDamage, boolean rescueVoid) {
    }

    public record Filter(int matrixPerEffectSecond, int mruPerEffect) {
    }

    public record Shunt(double ratio, int matrixPerMaxHealth) {
    }

    public static final Rewind REWIND_DEFAULTS = new Rewind(5, 60, 6000, 50_000, 5000, true);
    public static final Filter FILTER_DEFAULTS = new Filter(20, 500);
    // 2000 = 原版 20 点最大生命时每点 100，和以前按点数换算的数一样
    public static final Shunt SHUNT_DEFAULTS = new Shunt(0.5D, 2000);
    public static final double MAX_SHUNT_RATIO = 0.9D;

    @Nullable
    private static ForgeConfigSpec.IntValue secondsBack;
    @Nullable
    private static ForgeConfigSpec.IntValue minAgeTicks;
    @Nullable
    private static ForgeConfigSpec.IntValue cooldownTicks;
    @Nullable
    private static ForgeConfigSpec.IntValue mruCost;
    @Nullable
    private static ForgeConfigSpec.IntValue matrixDamage;
    @Nullable
    private static ForgeConfigSpec.BooleanValue rescueVoid;
    @Nullable
    private static ForgeConfigSpec.IntValue matrixPerEffectSecond;
    @Nullable
    private static ForgeConfigSpec.IntValue mruPerEffect;
    @Nullable
    private static ForgeConfigSpec.DoubleValue ratio;
    @Nullable
    private static ForgeConfigSpec.IntValue matrixPerMaxHealth;

    @Nullable
    private static volatile Rewind testRewind;
    @Nullable
    private static volatile Filter testFilter;
    @Nullable
    private static volatile Shunt testShunt;

    private SurvivalModuleConfig() {
    }

    public static void define(ForgeConfigSpec.Builder builder) {
        builder.comment("Rewind Module (helmet): a fatal blow sends you back to where you stood a few seconds ago.",
                "回溯模块（头盔）：受到致命一击时退回几秒前站过的地方").push("rewind");
        secondsBack = builder.comment("Roughly how many seconds back you are sent. One position is remembered per second (in memory only), "
                                + "the last seconds_back × 2 are kept.",
                        "大约退回几秒前。每秒记一个位置（只在内存里），留最近 seconds_back × 2 个")
                .defineInRange("seconds_back", REWIND_DEFAULTS.secondsBack(), 1, 30);
        minAgeTicks = builder.comment("Only positions at least this many ticks old are used (20 = 1 second).",
                        "只用至少这么多刻以前的位置（20 = 1 秒）")
                .defineInRange("min_age_ticks", REWIND_DEFAULTS.minAgeTicks(), 0, 600);
        cooldownTicks = builder.comment("Cooldown after a rewind, in ticks; kept across relogs and deaths.",
                        "救下一次以后的冷却（刻），退出重进、死了都不清")
                .defineInRange("cooldown_ticks", REWIND_DEFAULTS.cooldownTicks(), 0, 1_728_000);
        mruCost = builder.comment("MRU spent per rewind (MRU storages you carry first, then the chestplate's own MRU). Spent only when the rewind happens.",
                        "每救一次花多少 MRU（先扣身上的储存物品，凑不够再扣胸甲自己存的）；救成了才扣")
                .defineInRange("mru_cost", REWIND_DEFAULTS.mruCost(), 0, 100_000_000);
        matrixDamage = builder.comment("Matrix damage added per rewind (capped by general.corruption.max_matrix_damage).",
                        "每救一次加多少矩阵损伤（不超过 general.corruption.max_matrix_damage）")
                .defineInRange("matrix_damage", REWIND_DEFAULTS.matrixDamage(), 0, 1_000_000);
        rescueVoid = builder.comment("Whether falling out of the world is rescued too. /kill never is.",
                        "掉进虚空摔死的救不救；/kill 一律不救")
                .define("rescue_void", REWIND_DEFAULTS.rescueVoid());
        builder.pop();

        builder.comment("Matrix Filter Module (helmet): harmful effects are not applied and become matrix damage instead.",
                "矩阵过滤模块（头盔）：有害的状态效果加不到身上，改记矩阵损伤").push("matrix_filter");
        matrixPerEffectSecond = builder.comment("Matrix damage per second of duration × (amplifier + 1) for each blocked effect (instant effects count as 1 second). "
                                + "An effect is only blocked if all of its matrix damage still fits under the cap.",
                        "拦下一个效果：每秒持续时间 ×（等级 + 1）记多少矩阵损伤（瞬间效果按 1 秒）；记不下这个效果的全部损伤时就不拦")
                .defineInRange("matrix_per_effect_second", FILTER_DEFAULTS.matrixPerEffectSecond(), 0, 100_000);
        mruPerEffect = builder.comment("MRU spent per newly blocked effect; the same effect arriving again while already blocked costs no MRU "
                                + "(only the extra duration is added as matrix damage). Not blocked if you can't pay.",
                        "每拦下一个新效果花多少 MRU；同一个效果在已拦下的时间里再来不收 MRU（超出的那段时间照记矩阵损伤）；付不起就不拦")
                .defineInRange("mru_per_effect", FILTER_DEFAULTS.mruPerEffect(), 0, 1_000_000);
        builder.pop();

        builder.comment("Matrix Shunt Module (chestplate): part of each magic damage is taken as matrix damage instead of health.",
                "矩阵分流模块（胸甲）：魔法伤害的一部分不扣血，改记矩阵损伤").push("matrix_shunt");
        ratio = builder.comment("Share of each magic damage that is shunted (only as much as still fits under the matrix damage cap).",
                        "每次魔法伤害分流掉的比例（只分流矩阵损伤还记得下的那部分）")
                .defineInRange("ratio", SHUNT_DEFAULTS.ratio(), 0.0D, MAX_SHUNT_RATIO);
        matrixPerMaxHealth = builder.comment("Matrix damage for shunted damage equal to your whole max health; scales with the share of max health "
                                + "(2000 = 100 per point at the vanilla 20 max health, 20 per 1% of max health at any health).",
                        "分流掉的伤害正好等于自己的最大生命时记多少矩阵损伤，按占最大生命的比例折算"
                                + "（2000 = 原版 20 点生命时每点 100；不论多少血，分走最大生命的 1% 记 20）")
                .defineInRange("matrix_per_max_health", SHUNT_DEFAULTS.matrixPerMaxHealth(), 0, 2_000_000);
        builder.pop();
    }

    public static Rewind rewind() {
        Rewind override = testRewind;
        if (override != null) {
            return override;
        }
        if (secondsBack == null) {
            return REWIND_DEFAULTS;
        }
        return new Rewind(ECConfig.get(secondsBack), ECConfig.get(minAgeTicks), ECConfig.get(cooldownTicks), ECConfig.get(mruCost),
                ECConfig.get(matrixDamage), ECConfig.get(rescueVoid));
    }

    public static Filter filter() {
        Filter override = testFilter;
        if (override != null) {
            return override;
        }
        if (matrixPerEffectSecond == null) {
            return FILTER_DEFAULTS;
        }
        return new Filter(ECConfig.get(matrixPerEffectSecond), ECConfig.get(mruPerEffect));
    }

    public static Shunt shunt() {
        Shunt override = testShunt;
        if (override != null) {
            return override;
        }
        if (ratio == null) {
            return SHUNT_DEFAULTS;
        }
        return new Shunt(ECConfig.get(ratio), ECConfig.get(matrixPerMaxHealth));
    }

    // 同一段同步代码里设、测、置回
    public static void setTestRewind(@Nullable Rewind values) {
        testRewind = values;
    }

    public static void setTestFilter(@Nullable Filter values) {
        testFilter = values;
    }

    public static void setTestShunt(@Nullable Shunt values) {
        testShunt = values;
    }
}
