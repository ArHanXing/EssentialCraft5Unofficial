package com.flameforge.essentialcraft5.client.vfx;

import com.flameforge.essentialcraft5.config.VfxClientConfig;
import net.minecraft.Util;
import net.minecraft.client.Minecraft;
import net.minecraft.client.ParticleStatus;
import net.minecraft.util.Mth;
import net.minecraft.util.RandomSource;
import net.minecraft.world.phys.Vec3;

// 设计时数量按 HIGH 档、近处写，count 再按档位、原版粒子设置、远近、帧率保护缩放；小数按概率进位，少量的特效不会被一刀切成 0。
// 录制工具逐帧离线渲染时帧时间不代表真实帧率，录制时把 governorEnabled 关掉。
public final class Vfx {

    public static final double LOD_NEAR = 24D;
    public static final double LOD_FAR = 80D;
    public static final double LOD_CULL = 128D;
    private static final double SLOW_FRAME_MS = 33D;
    private static final double FAST_FRAME_MS = 22D;

    public static boolean governorEnabled = true;
    /** 开发对照用：0 = 按配置和光影检测，1 = 强制稳妥画法，2 = 强制完整画法（光影包下会出错，看出错的样子用） */
    public static int forceMode = 0;
    /** 开发对照用：-1 = 按配置，0 / 1 / 2 = 强制 LOW / MEDIUM / HIGH（录低档样片用） */
    public static int forceQuality = -1;

    private static final RandomSource RANDOM = RandomSource.create();
    private static float governor = 1F;
    private static long lastFrameNanos;
    private static double frameAccumMs;
    private static int frameCount;
    private static boolean frameSafe;

    private Vfx() {
    }

    public static RandomSource random() {
        return RANDOM;
    }

    public static boolean safeMode() {
        return frameSafe;
    }

    private static boolean computeSafe() {
        if (!VfxShaders.ready() || forceMode == 1) {
            return true;
        }
        if (forceMode == 2) {
            return false;
        }
        return switch (VfxClientConfig.shaderPackMode()) {
            case SAFE -> true;
            case FULL -> false;
            case AUTO -> VfxCompat.shaderPackInUse();
        };
    }

    public static boolean distortionAllowed() {
        return !frameSafe && VfxShaders.distort() != null && VfxClientConfig.distortion()
                && quality() != VfxClientConfig.Quality.LOW && !Minecraft.useShaderTransparency();
    }

    public static VfxClientConfig.Quality quality() {
        if (forceQuality >= 0) {
            return VfxClientConfig.Quality.values()[Math.min(forceQuality, VfxClientConfig.Quality.values().length - 1)];
        }
        return VfxClientConfig.quality();
    }

    // 层数、分叉、装饰这类不能按比例缩的用结构档：2 全画，1 去掉外层辉光、二级分叉、地面电流这些次要装饰，0 只留芯和一层辉光
    public static int tier() {
        int t = switch (quality()) {
            case LOW -> 0;
            case MEDIUM -> 1;
            case HIGH -> 2;
        };
        return governor < 0.6F ? Math.max(0, t - 1) : t;
    }

    public static float scale() {
        float q = switch (quality()) {
            case LOW -> 0.35F;
            case MEDIUM -> 0.65F;
            case HIGH -> 1F;
        };
        ParticleStatus particles = Minecraft.getInstance().options.particles().get();
        if (particles == ParticleStatus.DECREASED) {
            q *= 0.5F;
        } else if (particles == ParticleStatus.MINIMAL) {
            q *= 0.2F;
        }
        return q * governor;
    }

    public static float lod(Vec3 at) {
        Vec3 camera = Minecraft.getInstance().gameRenderer.getMainCamera().getPosition();
        double d = camera.distanceTo(at);
        if (d <= LOD_NEAR) {
            return 1F;
        }
        if (d >= LOD_CULL) {
            return 0F;
        }
        return (float) Mth.clampedMap(d, LOD_NEAR, LOD_FAR, 1D, 0.25D);
    }

    public static boolean visibleAt(Vec3 at) {
        Vec3 camera = Minecraft.getInstance().gameRenderer.getMainCamera().getPosition();
        return camera.distanceToSqr(at) < LOD_CULL * LOD_CULL;
    }

    public static int count(float designed, Vec3 at) {
        float n = designed * scale() * lod(at);
        int whole = (int) n;
        return whole + (RANDOM.nextFloat() < n - whole ? 1 : 0);
    }

    // 分叉数、段数这类不是粒子的数量用；下限 0.3，再低形状会塌
    public static float detail(Vec3 at) {
        return Math.max(0.3F, scale() * lod(at));
    }

    static void beginFrame() {
        frameSafe = computeSafe();
        long now = Util.getNanos();
        if (lastFrameNanos != 0L) {
            double ms = (now - lastFrameNanos) / 1.0E6D;
            if (ms < 1000D) {
                frameAccumMs += ms;
                frameCount++;
            }
        }
        lastFrameNanos = now;
        if (frameAccumMs >= 1000D && frameCount > 0) {
            double average = frameAccumMs / frameCount;
            if (!governorEnabled) {
                governor = 1F;
            } else if (average > SLOW_FRAME_MS) {
                governor = Math.max(0.35F, governor * 0.85F);
            } else if (average < FAST_FRAME_MS) {
                governor = Math.min(1F, governor + 0.05F);
            }
            frameAccumMs = 0D;
            frameCount = 0;
        }
    }

    public static float governor() {
        return governor;
    }

    public static int argb(int rgb, float alpha) {
        int a = Mth.clamp(Math.round(alpha * 255F), 0, 255);
        return (a << 24) | (rgb & 0xFFFFFF);
    }

    public static int lerp(int from, int to, float t) {
        t = Mth.clamp(t, 0F, 1F);
        int a = (int) Mth.lerp(t, (from >>> 24) & 255, (to >>> 24) & 255);
        int r = (int) Mth.lerp(t, (from >> 16) & 255, (to >> 16) & 255);
        int g = (int) Mth.lerp(t, (from >> 8) & 255, (to >> 8) & 255);
        int b = (int) Mth.lerp(t, from & 255, to & 255);
        return (a << 24) | (r << 16) | (g << 8) | b;
    }

    public static int fade(int argb, float factor) {
        int a = Mth.clamp(Math.round(((argb >>> 24) & 255) * factor), 0, 255);
        return (a << 24) | (argb & 0xFFFFFF);
    }

    public static float easeOutCubic(float t) {
        t = Mth.clamp(t, 0F, 1F);
        float u = 1F - t;
        return 1F - u * u * u;
    }

    public static float easeInCubic(float t) {
        t = Mth.clamp(t, 0F, 1F);
        return t * t * t;
    }

    public static float easeOutExpo(float t) {
        t = Mth.clamp(t, 0F, 1F);
        return t >= 1F ? 1F : 1F - (float) Math.pow(2D, -10D * t);
    }

    public static float pulse(float t, float attack) {
        if (t <= 0F || t >= 1F) {
            return 0F;
        }
        return t < attack ? t / attack : 1F - easeInCubic((t - attack) / (1F - attack));
    }
}
