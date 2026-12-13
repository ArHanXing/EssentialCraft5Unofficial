package com.flameforge.essentialcraft5.hoanna.portal;

// 一次性的屏幕叠层最浓 0.40 ×「屏幕扭曲效果」，按等待进度线性渐显，离门后至多 0.5 秒淡到 0；不旋转、不反胃、不闪。
// 强度每刻只朝目标走一步，离开一下又马上回去不会一下子亮起来；站满等待时间后迟迟没传走（服务端拒了）就当离开淡掉，不一直绿着。
public final class PortalOverlayCurve {

    public static final float MAX_ALPHA = 0.40F;
    public static final int FADE_OUT_TICKS = 10;
    // 等待时间更短（创造模式等 1 刻）也按这个速度，免得一下子亮起来
    public static final int MIN_RISE_TICKS = 20;
    public static final int STALL_TICKS = 40;
    public static final float BAND = 0.25F;

    private PortalOverlayCurve() {
    }

    public static float progress(int insideTicks, int waitTicks) {
        if (waitTicks <= 0) {
            return insideTicks > 0 ? 1F : 0F;
        }
        return clamp01((float) insideTicks / waitTicks);
    }

    public static float step(float current, float target, int waitTicks) {
        float rise = 1F / Math.max(MIN_RISE_TICKS, waitTicks);
        float fall = 1F / FADE_OUT_TICKS;
        float next = target > current ? Math.min(target, current + rise) : Math.max(target, current - fall);
        return clamp01(next);
    }

    public static float alpha(float strength, double screenEffectScale) {
        return MAX_ALPHA * clamp01(strength) * clamp01((float) screenEffectScale);
    }

    private static float clamp01(float value) {
        return value > 0F ? Math.min(value, 1F) : 0F;
    }
}
