package com.flameforge.essentialcraft5.hoanna;

import com.flameforge.essentialcraft5.registry.ECHoannaFramework;
import net.minecraft.world.level.Level;
import org.jetbrains.annotations.Nullable;

// 潮位只看月相：纯函数，两端用同一个公式算，不发包、不存档。
// 关掉潮汐时 T 恒为 0.5 而不是 0，这时跟潮位走的倍数一律回到 ×1；坍缩的 1 + 0.5T 在 0.5 时是 ×1.25，所以那边看 active 另判。
// 关掉时潮晶芽改成每个夜里都长、几率 ×3/8，平均产量和开着时一样：潮晶是 2 阶主线材料，不能只剩世界生成时长好的那些。
// GameTest 用 setTestOverride 固定潮位，别去拨月相。
public final class HoannaTide {

    public static final float SPRING_TIDE = 0.75F;
    public static final float DISABLED_VALUE = 0.5F;
    public static final int PHASES = 8;

    @Nullable
    private static volatile Float testOverride;

    private HoannaTide() {
    }

    public static float value(int moonPhase) {
        int p = Math.floorMod(moonPhase, PHASES);
        return 1F - Math.min(p, PHASES - p) / 4F;
    }

    public static float value(@Nullable Level level) {
        Float test = testOverride;
        if (test != null) {
            return test;
        }
        if (!enabled() || level == null) {
            return DISABLED_VALUE;
        }
        return value(level.getMoonPhase());
    }

    public static boolean isSpringTide(@Nullable Level level) {
        return value(level) >= SPRING_TIDE;
    }

    public static boolean isSpringTide(float value) {
        return value >= SPRING_TIDE;
    }

    public static boolean active() {
        return testOverride != null || enabled();
    }

    public static boolean enabled() {
        return ECHoannaFramework.Config.tideEnabled();
    }

    // 覆盖值是全局的，用完一定在 finally 里还原
    public static void setTestOverride(@Nullable Float value) {
        testOverride = value;
    }
}
