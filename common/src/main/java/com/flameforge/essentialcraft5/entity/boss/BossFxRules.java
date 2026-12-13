package com.flameforge.essentialcraft5.entity.boss;

// 不 import 任何客户端类：GameTest 在专用服上直接测它，客户端只从这里取数
// 护眼规矩同海纳尔的画面：状态切换至少 10 秒淡入淡出，颜色另外计时；常驻叠层只画边缘，合计最浓 0.20
// 亮度突变不超过 0.1 次 / 秒，只许一次性闪光；开了「隐藏闪电闪烁」峰值只剩 1/3、间隔翻倍
public final class BossFxRules {

    public static final int FADE_TICKS = 200;
    public static final float EDGE_MAX = 0.20F;
    public static final float EDGE_BAND = 0.22F;
    public static final int FLASH_INTERVAL = 200;
    public static final float FLASH_MAX = 0.35F;
    public static final int FLASH_TICKS = 12;
    public static final float FLASH_REDUCED = 1F / 3F;

    private BossFxRules() {
    }

    public static float edgeAlpha(float strength) {
        return clamp01(strength) * EDGE_MAX;
    }

    public static float combinedEdge(float... alphas) {
        float sum = 0F;
        for (float alpha : alphas) {
            if (alpha > 0F && Float.isFinite(alpha)) {
                sum += alpha;
            }
        }
        return Math.min(EDGE_MAX, sum);
    }

    public static float edgeScale(float sum) {
        return sum > EDGE_MAX ? EDGE_MAX / sum : 1F;
    }

    public static float flashPeak(float requested, boolean hideFlashes) {
        float peak = Math.min(FLASH_MAX, clamp01(requested));
        return hideFlashes ? peak * FLASH_REDUCED : peak;
    }

    public static int flashInterval(boolean hideFlashes) {
        return hideFlashes ? FLASH_INTERVAL * 2 : FLASH_INTERVAL;
    }

    public static float flashAlpha(float peak, float age) {
        if (!(age >= 0F) || age >= FLASH_TICKS) {
            return 0F;
        }
        return peak * (1F - age / FLASH_TICKS);
    }

    public static float clamp01(float value) {
        return value > 0F ? Math.min(1F, value) : 0F;
    }

    public static float smoothstep(float t) {
        float x = clamp01(t);
        return x * x * (3F - 2F * x);
    }

    public static int lerpRgb(int from, int to, float t) {
        float x = clamp01(t);
        int r = lerpChannel((from >> 16) & 0xFF, (to >> 16) & 0xFF, x);
        int g = lerpChannel((from >> 8) & 0xFF, (to >> 8) & 0xFF, x);
        int b = lerpChannel(from & 0xFF, to & 0xFF, x);
        return (r << 16) | (g << 8) | b;
    }

    private static int lerpChannel(int from, int to, float t) {
        return Math.round(from + (to - from) * t);
    }

    public static final class Fade {

        private float from;
        private float target;
        private float current;
        private float previous;
        private int duration = FADE_TICKS;
        private int age = FADE_TICKS;

        public void retarget(float value, int duration) {
            float clamped = clamp01(value);
            if (clamped == target) {
                return;
            }
            from = current;
            target = clamped;
            this.duration = Math.max(FADE_TICKS, duration);
            age = 0;
        }

        public void retarget(float value) {
            retarget(value, FADE_TICKS);
        }

        public void tick() {
            previous = current;
            if (age < duration) {
                age++;
                current = from + (target - from) * smoothstep(age / (float) duration);
            } else {
                current = target;
            }
        }

        public float value(float partial) {
            return previous + (current - previous) * clamp01(partial);
        }

        public float current() {
            return current;
        }

        public float target() {
            return target;
        }

        public boolean finished() {
            return target <= 0F && current <= 0F && previous <= 0F;
        }
    }

    public static final class ColorFade {

        private int from;
        private int target;
        private int current;
        private int previous;
        private int age = FADE_TICKS;

        public void snap(int rgb) {
            int value = rgb & 0xFFFFFF;
            from = value;
            target = value;
            current = value;
            previous = value;
            age = FADE_TICKS;
        }

        public void retarget(int rgb) {
            int value = rgb & 0xFFFFFF;
            if (value == target) {
                return;
            }
            from = current;
            target = value;
            age = 0;
        }

        public void tick() {
            previous = current;
            if (age < FADE_TICKS) {
                age++;
                current = lerpRgb(from, target, smoothstep(age / (float) FADE_TICKS));
            } else {
                current = target;
            }
        }

        public int value(float partial) {
            return lerpRgb(previous, current, partial);
        }

        public int current() {
            return current;
        }

        public int target() {
            return target;
        }
    }

    public static final class FlashLimiter {

        private long last = Long.MIN_VALUE / 2;

        public boolean tryFlash(long now, int interval) {
            if (now - last < interval) {
                return false;
            }
            last = now;
            return true;
        }

        public void reset() {
            last = Long.MIN_VALUE / 2;
        }
    }
}
