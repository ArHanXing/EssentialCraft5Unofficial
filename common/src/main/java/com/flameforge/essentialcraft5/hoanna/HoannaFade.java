package com.flameforge.essentialcraft5.hoanna;

import com.flameforge.essentialcraft5.hoanna.event.HoannaEvent;

// 起点取 max(start, visibleFrom)：半路进海纳尔时事件早就开始了，画面也从到达那一刻起淡入，不会一进来就整屏变暗。
// 相邻两个 0.5 tick 的强度差 ≤ 1.5 / 时长 × 0.5，地震淡入 60 tick 时是 0.0125，GameTest 守着 ≤ 0.02。
public final class HoannaFade {

    public static final int FADE_TICKS = 200;
    // 地震晃动来得快一些、停得稍慢
    public static final int QUAKE_FADE_IN = 60;
    public static final int QUAKE_FADE_OUT = 100;
    public static final int STOP_TICKS = 200;

    private HoannaFade() {
    }

    public static int fadeIn(HoannaEvent event) {
        return event == HoannaEvent.EARTHQUAKE ? QUAKE_FADE_IN : FADE_TICKS;
    }

    public static int fadeOut(HoannaEvent event) {
        return event == HoannaEvent.EARTHQUAKE ? QUAKE_FADE_OUT : FADE_TICKS;
    }

    public static float smoothstep(double x) {
        if (x <= 0D) {
            return 0F;
        }
        if (x >= 1D) {
            return 1F;
        }
        return (float) (x * x * (3D - 2D * x));
    }

    public static float active(HoannaEvent event, double t, long start, long end, long visibleFrom) {
        if (event.isNone() || end <= start) {
            return 0F;
        }
        double from = Math.max(start, visibleFrom);
        return smoothstep((t - from) / fadeIn(event)) * smoothstep((end - t) / fadeOut(event));
    }

    public static float stopping(float from, double t, long stoppedAt) {
        if (from <= 0F) {
            return 0F;
        }
        double left = 1D - (t - stoppedAt) / STOP_TICKS;
        if (left >= 1D) {
            return from;
        }
        return left <= 0D ? 0F : (float) (from * left);
    }
}
