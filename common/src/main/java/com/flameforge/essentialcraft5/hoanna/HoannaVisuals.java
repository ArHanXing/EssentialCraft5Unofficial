package com.flameforge.essentialcraft5.hoanna;

import com.flameforge.essentialcraft5.hoanna.event.HoannaEvent;
import net.minecraft.util.Mth;
import net.minecraft.util.RandomSource;
import net.minecraft.world.effect.MobEffectInstance;
import net.minecraft.world.effect.MobEffects;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.LivingEntity;

import javax.annotation.Nullable;
import java.util.List;
import java.util.Optional;

// common 类，不 import 客户端类：GameTest 在专用服上直接测，client/hoanna 下的天空、雾、晃动、雾团、晕影都只从这里取数。
// 护眼（★ 的 GameTest 守着）：★大面积彩度 ≤ 26，招牌色只放小面积；叠层只画边缘、最浓 0.20；天空无常驻动画；★电弧全局限频，关闪烁时峰值约 1/3。
// ★天体同原版太阳角速度，晃动只动画面不动准星；★地平线带不靠雾距离，天空雾被推远也不出硬线；★黑暗时火把照亮，毒雾离镜头 3.5 格内淡出。
// 预算：天空每帧 ≤ 8 次绘制、CPU ≤ 0.05 ms、稳态不分配，毒雾雾团 GPU ≤ 0.3 ms；配色取研究手册的 MRU 渐变，辐射用 EC 的紫不用核绿。
public final class HoannaVisuals {

    private HoannaVisuals() {
    }

    // NaN 为不画云，原版 LevelRenderer 和常见的渲染优化模组都直接跳过；别自己画云，会绕开渲染优化、远景模组的云雾
    public static final float CLOUD_HEIGHT = Float.NaN;

    // 主世界是 0.94 / 0.06、0.91 / 0.09；这里夜里的下限约翻倍、略偏蓝紫
    public static final float FOG_SCALE_RG = 0.88F;
    public static final float FOG_BASE_RG = 0.12F;
    public static final float FOG_SCALE_B = 0.84F;
    public static final float FOG_BASE_B = 0.16F;

    public static float fogBrightnessFactor(int channel, float brightness) {
        return channel == 2 ? brightness * FOG_SCALE_B + FOG_BASE_B : brightness * FOG_SCALE_RG + FOG_BASE_RG;
    }

    // 雾在日出方向的混色也用它，转头时雾色摆动随之变小
    public static final float SUNRISE_ALPHA_SCALE = 0.55F;

    // 时间窗和强度曲线照原版 getSunriseColor，只换颜色、压低不透明度；从 #9E5C80 灰紫经 #B16B75 玫瑰到 #C49C6B 暖沙
    public static float[] sunrise(float timeOfDay, float[] out) {
        float f1 = Mth.cos(timeOfDay * ((float) Math.PI * 2F));
        if (f1 < -0.4F || f1 > 0.4F) {
            return null;
        }
        float f3 = f1 / 0.4F * 0.5F + 0.5F;
        float f4 = 1F - (1F - Mth.sin(f3 * (float) Math.PI)) * 0.99F;
        f4 *= f4;
        out[0] = 0.62F + 0.15F * f3;
        out[1] = 0.36F + 0.25F * f3 * f3;
        out[2] = 0.50F - 0.08F * f3;
        out[3] = f4 * SUNRISE_ALPHA_SCALE;
        return out;
    }

    // 和原版天空亮度同一条曲线
    public static float daylight(float timeOfDay) {
        return Mth.clamp(Mth.cos(timeOfDay * ((float) Math.PI * 2F)) * 2F + 0.5F, 0F, 1F);
    }

    public static float night(float timeOfDay) {
        return 1F - daylight(timeOfDay);
    }

    public static final int SUN_ARRAY_TINT = 0xB08A64;
    public static final float SUN_ARRAY_TINT_MAX = 0.18F;
    public static final int QUAKE_TINT = 0x7A6A58;
    public static final float QUAKE_TINT_MAX = 0.10F;
    public static final int FUME_TINT = 0x6E7A4E;
    public static final float FUME_TINT_MAX = 0.40F;
    public static final float DARKNESS_SKY = 0.25F;
    // 只给天穹逐分量取大；GameTest 守着它不被染色压到更暗
    public static final int NIGHT_SKY_FLOOR = 0x0E1018;
    // 彩度约 23，守大面积低饱和
    public static final int STORM_TINT = 0x40385A;
    public static final float STORM_TINT_MAX = 0.35F;

    // 顺序：日阵 → 地震 → 毒雾 → 黑暗，黑暗最后乘，f = 1 时输出正好是输入 × 0.25。
    // 分量是 0~1 的线性 sRGB，和原版雾色同一个空间。
    public static void tint(float r, float g, float b, float darkness, float sunArray, float daylight, float quake, float fume, float[] out) {
        tint(r, g, b, darkness, sunArray, daylight, quake, fume, 0F, out);
    }

    // 风暴和别的天灾不会同时开着，淡出重叠时风暴在毒雾之后、黑暗之前混
    public static void tint(float r, float g, float b, float darkness, float sunArray, float daylight, float quake, float fume, float storm,
                            float[] out) {
        float cr = r;
        float cg = g;
        float cb = b;
        float k = SUN_ARRAY_TINT_MAX * clamp01(sunArray) * clamp01(daylight);
        if (k > 0F) {
            cr = Mth.lerp(k, cr, red(SUN_ARRAY_TINT));
            cg = Mth.lerp(k, cg, green(SUN_ARRAY_TINT));
            cb = Mth.lerp(k, cb, blue(SUN_ARRAY_TINT));
        }
        k = QUAKE_TINT_MAX * clamp01(quake);
        if (k > 0F) {
            cr = Mth.lerp(k, cr, red(QUAKE_TINT));
            cg = Mth.lerp(k, cg, green(QUAKE_TINT));
            cb = Mth.lerp(k, cb, blue(QUAKE_TINT));
        }
        k = FUME_TINT_MAX * clamp01(fume);
        if (k > 0F) {
            cr = Mth.lerp(k, cr, red(FUME_TINT));
            cg = Mth.lerp(k, cg, green(FUME_TINT));
            cb = Mth.lerp(k, cb, blue(FUME_TINT));
        }
        k = STORM_TINT_MAX * clamp01(storm);
        if (k > 0F) {
            cr = Mth.lerp(k, cr, red(STORM_TINT));
            cg = Mth.lerp(k, cg, green(STORM_TINT));
            cb = Mth.lerp(k, cb, blue(STORM_TINT));
        }
        float dark = Mth.lerp(clamp01(darkness), 1F, DARKNESS_SKY);
        out[0] = clamp01(cr * dark);
        out[1] = clamp01(cg * dark);
        out[2] = clamp01(cb * dark);
    }

    // 雾不取下限，只给天穹用
    public static void applyNightFloor(float[] rgb) {
        rgb[0] = Math.max(rgb[0], red(NIGHT_SKY_FLOOR));
        rgb[1] = Math.max(rgb[1], green(NIGHT_SKY_FLOOR));
        rgb[2] = Math.max(rgb[2], blue(NIGHT_SKY_FLOOR));
    }

    // 照原版 buildSkyDisc(16)：外沿仰角 atan(16/512) ≈ 1.79°
    public static final float SKY_DISC_HEIGHT = 16F;
    public static final float SKY_DISC_RADIUS = 512F;

    // 最低一环 −90°：整个下半球都要画到，不然视距小时被远平面裁掉的那一圈没写像素，开光影时光影包会在那里画它自己的天
    public static final float[] HORIZON_RINGS = {-90F, -10F, 0F, 4F, 5F, 6F, 7F, 8.5F, 10F, 12F, 14.5F, 17.5F, 21F, 25F, 30F};
    /** 带子半径：必须 ≤ 100（远平面 = 视距 × 64 格，视距 2 时只有 128；GameRenderer.getDepthFar） */
    public static final float HORIZON_RADIUS = 80F;
    public static final int HORIZON_SEGMENTS = 32;
    // 带子不带雾、按仰角给 alpha：别的模组把天空雾终点推远时，地平线也至少有这么厚的一层尘霾，不会挤成一道硬线。
    // 192 是原版视距 12 时天空雾的终点；视距更小时天空雾本来就比它厚，叠上去雾霭略高一点。
    public static final float HORIZON_REF_DISTANCE = 192F;

    // 往上取原版天空雾在参考距离下的雾量 smoothstep(0, 192, 16 / tan e)，再线性拉到最高一环正好为 0，单调不增
    public static float horizonAlpha(float elevationDeg) {
        if (elevationDeg <= 0F) {
            return 1F;
        }
        float top = HORIZON_RINGS[HORIZON_RINGS.length - 1];
        if (elevationDeg >= top) {
            return 0F;
        }
        float atTop = horizonRaw(top);
        return clamp01((horizonRaw(elevationDeg) - atTop) / (1F - atTop));
    }

    private static float horizonRaw(float elevationDeg) {
        float distance = SKY_DISC_HEIGHT / (float) Math.tan(elevationDeg * Mth.DEG_TO_RAD);
        return smoothstep(0F, HORIZON_REF_DISTANCE, distance);
    }

    public static float horizonBandAlpha(float elevationDeg) {
        float[] rings = HORIZON_RINGS;
        if (elevationDeg <= rings[0]) {
            return horizonAlpha(rings[0]);
        }
        for (int i = 0; i + 1 < rings.length; i++) {
            if (elevationDeg <= rings[i + 1]) {
                float t = (elevationDeg - rings[i]) / (rings[i + 1] - rings[i]);
                return Mth.lerp(t, horizonAlpha(rings[i]), horizonAlpha(rings[i + 1]));
            }
        }
        return 0F;
    }

    public static final float DARK_SKY_LIGHT = 0.22F;
    public static final float DARK_BLOCK_LIGHT = 0.88F;

    // 在 Forge 的 adjustLightmapColors 里乘：那一步在夜视和伽马之前，夜视药水、亮度滑块照常有效
    public static float lightmapFactor(float darkness, int blockLight) {
        float lit = Mth.lerp(Mth.clamp(blockLight, 0, 15) / 15F, DARK_SKY_LIGHT, DARK_BLOCK_LIGHT);
        return Mth.lerp(clamp01(darkness), 1F, lit);
    }

    public enum Kind {
        SUN, MOON
    }

    // 全部挂在原版太阳的同一个转动上、和太阳同速：φ 是沿轨道的固定相位差，θ 是离开轨道的纬度。原版太阳半边长 30、月亮 20。
    public record Body(String id, Kind kind, float phi, float theta, float halfSize, int rgb, float brightness, float speed,
                       int phaseOffset, boolean extra) {

        public float channel(int c) {
            int v = c == 0 ? rgb >> 16 & 255 : c == 1 ? rgb >> 8 & 255 : rgb & 255;
            return v / 255F * brightness;
        }
    }

    /**
     * 顶点 alpha 恒为 1：1.20.1 的 {@code position_tex_color} 着色器在「贴图 alpha × 顶点 alpha < 0.1」时丢弃片元，
     * 亮度差放在 RGB 里，淡入淡出全走 {@code setShaderColor} 的 alpha
     */
    public static final float BODY_VERTEX_ALPHA = 1F;

    public static final List<Body> BODIES = List.of(
            new Body("main_sun", Kind.SUN, 0F, 0F, 24F, 0xFFE9C8, 1F, 1F, 0, false),
            new Body("remnant_sun_a", Kind.SUN, 38F, 12F, 11F, 0xC8B0FF, 0.75F, 1F, 0, true),
            new Body("remnant_sun_b", Kind.SUN, -27F, -9F, 8F, 0xF0C0E8, 0.6F, 1F, 0, true),
            new Body("main_moon", Kind.MOON, 180F, 0F, 18F, 0xD8D4E8, 1F, 1F, 0, false),
            new Body("companion_moon", Kind.MOON, 205F, 10F, 9F, 0xB8A8D8, 0.8F, 1F, 4, true));

    public static final List<Body> SUN_ARRAY_BODIES = List.of(
            new Body("array_sun_1", Kind.SUN, 52F, 8F, 12F, 0xFFE9C8, 0.70F, 1F, 0, false),
            new Body("array_sun_2", Kind.SUN, -52F, -14F, 10F, 0xC8B0FF, 0.66F, 1F, 0, false),
            new Body("array_sun_3", Kind.SUN, 71F, 5F, 9F, 0xF0C0E8, 0.62F, 1F, 0, false),
            new Body("array_sun_4", Kind.SUN, -71F, -6F, 8F, 0xFFE9C8, 0.58F, 1F, 0, false),
            new Body("array_sun_5", Kind.SUN, 95F, 16F, 7F, 0xC8B0FF, 0.54F, 1F, 0, false),
            new Body("array_sun_6", Kind.SUN, -95F, -11F, 6F, 0xF0C0E8, 0.50F, 1F, 0, false));

    public static final float BODY_DISTANCE = 100F;

    public static float celestialAlpha(float rain, float darkness) {
        return clamp01(1F - rain) * clamp01(1F - darkness);
    }

    // 照原版 drawStars 的生成法、固定种子；原作没有星星
    public static final int STAR_COUNT = 900;
    public static final long STAR_SEED = 20260929L;
    public static final float STAR_MIN_SIZE = 0.10F;
    public static final float STAR_MAX_SIZE = 0.20F;
    public static final float STAR_RADIUS = 100F;
    public static final int STAR_COLOR = 0xD8D0F0;
    public static final float STAR_DARKNESS_BONUS = 0.35F;

    // rgb 和 alpha 都乘它，加色混合下实际强度约是它的平方，同原版
    public static float starAlpha(float starBrightness, float rain, float darkness) {
        return clamp01(starBrightness * clamp01(1F - rain) + STAR_DARKNESS_BONUS * clamp01(darkness));
    }

    public static final float AURORA_TILT = 35F;
    public static final float AURORA_ARC = 220F;
    public static final float AURORA_HALF_WIDTH = 9F;
    public static final int AURORA_SEGMENTS = 96;
    public static final float AURORA_RADIUS = 100F;
    // 研究手册的 MRU 渐变（CodexTheme.MRU_*）各和 #8C80B0 混 40%，压低彩度
    public static final int[] AURORA_COLORS = {mix(0x6A40FF, 0x8C80B0, 0.4F), mix(0xA050FF, 0x8C80B0, 0.4F), mix(0xF050F0, 0x8C80B0, 0.4F)};
    public static final float AURORA_STAR_ALPHA = 0.10F;
    public static final float AURORA_DARKNESS_ALPHA = 0.08F;

    public static float auroraAlpha(float starBrightness, float rain, float darkness) {
        return AURORA_STAR_ALPHA * Math.min(1F, starBrightness * 2F * clamp01(1F - rain)) + AURORA_DARKNESS_ALPHA * clamp01(darkness);
    }

    public static final float AURORA_TIDE_BASE = 0.6F;
    public static final float AURORA_TIDE_SCALE = 0.8F;
    public static final float STORM_AURORA_ALPHA = 1.5F;
    public static final float AURORA_MAX_ALPHA = 0.20F;
    public static final float STORM_AURORA_LOWER = 0.75F;
    public static final float STORM_AURORA_WIDEN = 1.6F;

    public static float auroraTideFactor(float tide) {
        return AURORA_TIDE_BASE + AURORA_TIDE_SCALE * clamp01(tide);
    }

    // 风暴中夜色至少取风暴淡入值 × (1 − 雨)：风暴从黄昏起，天还没黑透光幕就出来。
    // T = 0.5、风暴 0 时和三个参数的版本完全一样。
    public static float auroraAlpha(float starBrightness, float rain, float darkness, float tide, float storm) {
        float s = clamp01(storm);
        float dry = clamp01(1F - rain);
        float night = Math.max(Math.min(1F, starBrightness * 2F * dry), s * dry);
        float base = AURORA_STAR_ALPHA * night * auroraTideFactor(tide) + AURORA_DARKNESS_ALPHA * clamp01(darkness);
        return Math.min(AURORA_MAX_ALPHA, base * Mth.lerp(s, 1F, STORM_AURORA_ALPHA));
    }

    public static float stormAuroraLower(float storm) {
        return Mth.lerp(clamp01(storm), 1F, STORM_AURORA_LOWER);
    }

    public static float stormAuroraWiden(float storm) {
        return Mth.lerp(clamp01(storm), 1F, STORM_AURORA_WIDEN);
    }

    public static float auroraEnvelope(float s) {
        return Mth.sin(clamp01(s) * (float) Math.PI);
    }

    public static final int ARC_LIFETIME = 12;
    public static final int ARC_RISE = 2;
    public static final int ARC_HOLD = 1;
    public static final float ARC_PEAK = 0.35F;
    public static final float ARC_PEAK_REDUCED = 0.12F;
    // 线圈待机电弧 COIL_IDLE 的颜色与 #B0A0D0 混 30%
    public static final int ARC_COLOR = mix(0xFF33FF, 0xB0A0D0, 0.3F);
    public static final float ARC_RADIUS = 90F;
    public static final float ARC_MIN_ELEVATION = 4F;
    public static final float ARC_MAX_ELEVATION = 18F;
    public static final float ARC_MIN_SPAN = 6F;
    public static final float ARC_MAX_SPAN = 14F;

    public static float arcAlpha(float age, boolean reduced) {
        if (age < 0F || age >= ARC_LIFETIME) {
            return 0F;
        }
        float peak = reduced ? ARC_PEAK_REDUCED : ARC_PEAK;
        if (age < ARC_RISE) {
            return peak * age / ARC_RISE;
        }
        if (age < ARC_RISE + ARC_HOLD) {
            return peak;
        }
        return peak * (ARC_LIFETIME - age) / (ARC_LIFETIME - ARC_RISE - ARC_HOLD);
    }

    public static boolean arcAllowed(float night, float darkness) {
        return night > 0.5F || darkness > 0.5F;
    }

    // 隐藏闪烁时离上一道不到 2 × MIN_INTERVAL 一律不出，中途打开开关也守得住。
    // GameTest 用 1 万个种子各跑 2 小时游戏时间测。
    public static final class ArcLimiter {

        public static final int MIN_INTERVAL = 240;
        public static final int MAX_INTERVAL = 400;
        public static final int REDUCED_FACTOR = 2;

        private long nextAt = Long.MIN_VALUE / 4;
        private long lastFire = Long.MIN_VALUE / 4;

        public boolean tryFire(long tick, float night, float darkness, boolean reduced, RandomSource random) {
            if (tick < nextAt || !arcAllowed(night, darkness)) {
                return false;
            }
            if (reduced && tick - lastFire < (long) MIN_INTERVAL * REDUCED_FACTOR) {
                return false;
            }
            lastFire = tick;
            nextAt = tick + interval(random, reduced);
            return true;
        }

        public long readyAt() {
            return nextAt;
        }

        public void reset() {
            nextAt = Long.MIN_VALUE / 4;
            lastFire = Long.MIN_VALUE / 4;
        }

        public static int interval(RandomSource random, boolean reduced) {
            int base = MIN_INTERVAL + random.nextInt(MAX_INTERVAL - MIN_INTERVAL + 1);
            return reduced ? base * REDUCED_FACTOR : base;
        }
    }

    public static final float MAX_ROLL = 1.5F;
    public static final float MAX_PITCH = 1.0F;
    static final float ROLL_A1 = 0.45F;
    static final float ROLL_F1 = 0.9F;
    static final float ROLL_A2 = 0.25F;
    static final float ROLL_F2 = 1.7F;
    static final float PITCH_A1 = 0.25F;
    static final float PITCH_F1 = 1.3F;
    static final float PITCH_A2 = 0.12F;
    static final float PITCH_F2 = 2.1F;
    private static final double PHI_1 = 0.0D;
    private static final double PHI_2 = 1.9D;
    private static final double PHI_3 = 0.7D;
    private static final double PHI_4 = 2.6D;
    // 持续 1.5 秒正好 3 个周期，头尾都是 0，不跳
    public static final float JOLT_ROLL = 1.0F;
    public static final float JOLT_PITCH = 0.6F;
    public static final float JOLT_HZ = 2.0F;
    public static final float JOLT_TAU = 0.6F;
    public static final float JOLT_SECONDS = 1.5F;

    // 时间一律用秒（游戏刻 / 20）；每帧调，不分配
    public static final class JoltTrack {

        public static final int CAPACITY = 4;
        private final double[] start = new double[CAPACITY];
        private final float[] strength = new float[CAPACITY];
        private int next;

        public JoltTrack() {
            clear();
        }

        public void add(double seconds, float jolt) {
            start[next] = seconds;
            strength[next] = clamp01(jolt);
            next = (next + 1) % CAPACITY;
        }

        public void clear() {
            for (int i = 0; i < CAPACITY; i++) {
                start[i] = Double.NEGATIVE_INFINITY;
                strength[i] = 0F;
            }
            next = 0;
        }

        void sample(double t, float[] out) {
            float roll = 0F;
            float pitch = 0F;
            for (int i = 0; i < CAPACITY; i++) {
                double dt = t - start[i];
                if (strength[i] <= 0F || dt < 0D || dt > JOLT_SECONDS) {
                    continue;
                }
                float wave = (float) (Math.exp(-dt / JOLT_TAU) * Math.sin(2D * Math.PI * JOLT_HZ * dt)) * strength[i];
                roll += JOLT_ROLL * wave;
                pitch += JOLT_PITCH * wave;
            }
            out[0] = roll;
            out[1] = pitch;
        }
    }

    // 只改画面，在 ViewportEvent.ComputeCameraAngles 里加到 roll / pitch 上，不动真实朝向和准星
    public static void shake(double seconds, float quakeFade, JoltTrack jolts, float screenEffectScale, float cameraShake,
                             boolean exempt, float[] out) {
        float k = clamp01(quakeFade) * clamp01(screenEffectScale) * clamp01(cameraShake);
        if (exempt || k <= 0F) {
            out[0] = 0F;
            out[1] = 0F;
            return;
        }
        double w = 2D * Math.PI;
        float roll = (float) (ROLL_A1 * Math.sin(w * ROLL_F1 * seconds + PHI_1) + ROLL_A2 * Math.sin(w * ROLL_F2 * seconds + PHI_2));
        float pitch = (float) (PITCH_A1 * Math.sin(w * PITCH_F1 * seconds + PHI_3) + PITCH_A2 * Math.sin(w * PITCH_F2 * seconds + PHI_4));
        if (jolts != null) {
            jolts.sample(seconds, out);
            roll += out[0];
            pitch += out[1];
        }
        out[0] = Mth.clamp(Mth.clamp(roll, -MAX_ROLL, MAX_ROLL) * k, -MAX_ROLL, MAX_ROLL);
        out[1] = Mth.clamp(Mth.clamp(pitch, -MAX_PITCH, MAX_PITCH) * k, -MAX_PITCH, MAX_PITCH);
    }

    // sound.deep_noise 的定义里已乘 0.25、音高 0.5
    public static float joltVolume(float strength) {
        return 0.5F + 0.2F * clamp01(strength);
    }

    public static final int EMBER_FROM = 0xFFB066;
    public static final int EMBER_TO = 0x6A2E1A;
    public static final float EMBER_SCALE = 1.2F;
    public static final float EMBER_MIN_FADE = 0.2F;
    // 按粒子的最长寿命记账，见 HoannaEventVisuals
    public static final int MAX_EMBERS = 80;
    public static final int MAX_DUST = 40;
    public static final int STORM_MOTE_COLOR = 0xC8B0FF;
    public static final float STORM_MOTE_SCALE = 0.8F;
    public static final int STORM_MOTES_PER_TICK = 2;
    public static final float STORM_MOTE_RADIUS = 16F;
    // STORM_MOTE_RADIUS 本来就在它以内，留着给以后调半径时守着
    public static final float STORM_MOTE_MAX_DISTANCE = 24F;
    public static final int MAX_STORM_MOTES = 64;
    public static final float STORM_MOTE_MIN_FADE = 0.2F;
    public static final int HOTSPOT_MIN_BASE = 4;
    public static final int HOTSPOT_INTERVAL = 10;
    public static final float HOTSPOT_RADIUS = 8F;
    public static final int HOTSPOT_COLOR = 0x8C9A6E;
    public static final float HOTSPOT_SCALE = 0.6F;

    public static boolean hotspotVisible(int chunkBase) {
        return chunkBase >= HOTSPOT_MIN_BASE;
    }

    // 原作洞穴音每 tick 1%，这里压到 0.25%
    public static final float DARK_CAVE_CHANCE = 0.0025F;
    public static final float DARK_MONSTER_CHANCE = 0.001F;

    public static final int FUME_HAZE_COLOR = 0x98A66C;
    public static final float FUME_HAZE_MAX_ALPHA = 0.30F;
    public static final int FUME_PUFFS = 3;
    public static final float FUME_PUFF_MIN_RADIUS = 1.6F;
    public static final float FUME_PUFF_MAX_RADIUS = 2.2F;
    public static final float FUME_NEAR_START = 1.0F;
    public static final float FUME_NEAR_END = 3.5F;
    public static final float FUME_FAR_START = 40F;
    public static final float FUME_FAR_END = 56F;
    public static final float FUME_NEARBY_RANGE = 10F;

    // 光照每 tick 采一次，夜里雾团跟着暗，不会像原作那样越老越亮；多留 0.4 的底，夜里毒雾事件照样看得见危险在哪
    public static float fumeHazeAlpha(float light, float distance) {
        float near = smoothstep(FUME_NEAR_START, FUME_NEAR_END, distance);
        float far = 1F - smoothstep(FUME_FAR_START, FUME_FAR_END, distance);
        return FUME_HAZE_MAX_ALPHA * (0.4F + 0.6F * clamp01(light)) * near * far;
    }

    public static float fumeHazeShade(float light) {
        return 0.3F + 0.7F * clamp01(light);
    }

    // 原版 FogRenderer：效果最后 20 tick 雾距离和雾色慢慢恢复
    public static final int BLINDNESS_FADE_TICKS = 20;

    public static float blindnessStrength(int duration, boolean infinite) {
        return infinite ? 1F : clamp01(duration / (float) BLINDNESS_FADE_TICKS);
    }

    // 只认失明、黑暗：原版此时也不画天空，和 HoannaSkyRenderer.effectBlocksSky 同一个口径
    public static float visionBlocked(@Nullable Entity camera, float partialTick) {
        if (!(camera instanceof LivingEntity living)) {
            return 0F;
        }
        float blocked = 0F;
        MobEffectInstance blindness = living.getEffect(MobEffects.BLINDNESS);
        if (blindness != null) {
            blocked = blindnessStrength(blindness.getDuration(), blindness.isInfiniteDuration());
        }
        MobEffectInstance darkness = living.getEffect(MobEffects.DARKNESS);
        if (darkness != null) {
            Optional<MobEffectInstance.FactorData> factor = darkness.getFactorData();
            blocked = Math.max(blocked, factor.isPresent() ? clamp01(factor.get().getFactor(living, partialTick)) : 1F);
        }
        return blocked;
    }

    // 雾团用 position_color 画、不吃雾，不这样压的话失明时四周一片黑，毒雾却还是一团团亮着的黄绿
    public static float fumeHazeVisibility(float visionBlocked) {
        return 1F - clamp01(visionBlocked);
    }

    public static float fumeNearbyWeight(float distance) {
        return Math.max(0F, 1F - distance / FUME_NEARBY_RANGE);
    }

    public static final float FUME_FOG_THRESHOLD = 0.01F;
    // 只拉近、不推远：原终点已经 < 24 格（失明、黑暗、别的模组的近雾）时原样不动
    public static final float FUME_FOG_MIN_END = 24F;
    public static final float FUME_FOG_END_SCALE = 0.35F;
    public static final float FUME_FOG_START_SCALE = 0.1F;

    public static float fumeFogEnd(float p, float end) {
        return Mth.lerp(clamp01(p), end, Math.min(end, Math.max(FUME_FOG_MIN_END, end * FUME_FOG_END_SCALE)));
    }

    /** 毒雾近处的地形雾起点（随 p 连续变化，p 刚过门槛时不跳） */
    public static float fumeFogStart(float p, float start, float newEnd) {
        return Mth.lerp(clamp01(p), start, Math.min(start, newEnd * FUME_FOG_START_SCALE));
    }

    // 原作辐射效果色 0x660066 一系，不用核绿
    public static final int RADIATION_VIGNETTE_COLOR = 0x6B4A7E;
    public static final float RADIATION_VIGNETTE_BAND = 0.22F;
    public static final int RADIATION_VIGNETTE_FROM = 1_000;
    public static final int RADIATION_VIGNETTE_FULL = 30_000;
    public static final float RADIATION_VIGNETTE_MIN = 0.05F;
    public static final float RADIATION_VIGNETTE_MAX = 0.20F;
    public static final float RADIATION_VIGNETTE_RATE = 0.1F;

    public static float vignetteAlpha(int radiation) {
        if (radiation < RADIATION_VIGNETTE_FROM) {
            return 0F;
        }
        float t = (radiation - RADIATION_VIGNETTE_FROM) / (float) (RADIATION_VIGNETTE_FULL - RADIATION_VIGNETTE_FROM);
        return RADIATION_VIGNETTE_MIN + (RADIATION_VIGNETTE_MAX - RADIATION_VIGNETTE_MIN) * clamp01(t);
    }

    public static final int HUD_EXPANDED_TICKS = 200;
    public static final int HUD_FADE_TICKS = 10;

    public static int hudAccent(HoannaEvent event) {
        return switch (event) {
            case SUN_ARRAY -> 0xFFB347;
            case FUMES -> 0xA8C64A;
            case DARKNESS -> 0x7A5BA8;
            case EARTHQUAKE -> 0xB08A5A;
            case LEY_STORM -> 0x9B7FD4;
            default -> 0x9992A6;
        };
    }

    public static final int HUD_TOP_MARGIN = 4;

    // 原版 y + 10，血条下留 5 像素。被取消的事件照样算：自定义血条模组取消事件自己画，并用增量声明占多高
    public static int hudBossSlotBottom(int y, int increment, int lineHeight) {
        return y + increment - lineHeight;
    }

    public static int hudTop(int bossBottom) {
        return Math.max(HUD_TOP_MARGIN, bossBottom);
    }

    // 原版 Gui.renderHotbar：182 宽、以 screenWidth / 2 居中
    public static final int HOTBAR_HALF_WIDTH = 91;
    // 选中框、副手槽都从 screenHeight − 23 画起
    public static final int HOTBAR_ROW_TOP = 23;
    public static final int HUD_COLLAPSED_GAP = 2;
    public static final int HUD_COLLAPSED_HEIGHT = 13;
    public static final int HUD_EDGE_MARGIN = 2;

    // 展开态在顶部居中让人看见来了什么；收起后要挂几十分钟，挪到快捷栏左端的左上方，原版 HUD 在这一块是空的。
    // 血量、饥饿、经验、副手槽都在快捷栏那一栏或那一行里，聊天栏底在 screenHeight − 40 碰不到；放不下时退回顶部居中。
    public static void hudCollapsedPos(int screenWidth, int screenHeight, int w, int h, int top, int[] out) {
        int right = screenWidth / 2 - HOTBAR_HALF_WIDTH - HUD_COLLAPSED_GAP;
        int x = right - w;
        int y = screenHeight - HOTBAR_ROW_TOP - HUD_COLLAPSED_GAP - h;
        if (x < HUD_EDGE_MARGIN || y < top) {
            x = (screenWidth - w) / 2;
            y = top;
        }
        out[0] = x;
        out[1] = y;
    }

    public static String formatRemaining(int ticks) {
        int seconds = Math.max(0, (ticks + 19) / 20);
        int minutes = Math.min(999, seconds / 60);
        int rest = seconds % 60;
        return minutes + ":" + (rest < 10 ? "0" : "") + rest;
    }

    public static float approach(float current, float target, float rate) {
        float next = current + (target - current) * rate;
        return Math.abs(target - next) < 0.001F ? target : next;
    }

    public static float smoothstep(float e0, float e1, float x) {
        if (e1 == e0) {
            return x < e0 ? 0F : 1F;
        }
        float t = clamp01((x - e0) / (e1 - e0));
        return t * t * (3F - 2F * t);
    }

    public static float clamp01(float v) {
        return v <= 0F ? 0F : v >= 1F ? 1F : v;
    }

    public static float red(int rgb) {
        return (rgb >> 16 & 255) / 255F;
    }

    public static float green(int rgb) {
        return (rgb >> 8 & 255) / 255F;
    }

    public static float blue(int rgb) {
        return (rgb & 255) / 255F;
    }

    public static int mix(int a, int b, float t) {
        int r = Math.round(Mth.lerp(t, a >> 16 & 255, b >> 16 & 255));
        int g = Math.round(Mth.lerp(t, a >> 8 & 255, b >> 8 & 255));
        int bl = Math.round(Mth.lerp(t, a & 255, b & 255));
        return r << 16 | g << 8 | bl;
    }

    // 和 tools/gen/hoanna_biomes.py 的 lab() 算法一致，群系表自检和这里要对得上
    public static void lab(float r, float g, float b, float[] out) {
        double lr = linear(r);
        double lg = linear(g);
        double lb = linear(b);
        double x = (0.4124D * lr + 0.3576D * lg + 0.1805D * lb) / 0.95047D;
        double y = 0.2126D * lr + 0.7152D * lg + 0.0722D * lb;
        double z = (0.0193D * lr + 0.1192D * lg + 0.9505D * lb) / 1.08883D;
        double fx = labF(x);
        double fy = labF(y);
        double fz = labF(z);
        out[0] = (float) (116D * fy - 16D);
        out[1] = (float) (500D * (fx - fy));
        out[2] = (float) (200D * (fy - fz));
    }

    // 判断紫不紫用 C*：HSV 饱和度在很暗的颜色上会虚高
    public static float chroma(float r, float g, float b) {
        float[] lab = new float[3];
        lab(r, g, b, lab);
        return (float) Math.hypot(lab[1], lab[2]);
    }

    public static float chroma(int rgb) {
        return chroma(red(rgb), green(rgb), blue(rgb));
    }

    public static float lightness(float r, float g, float b) {
        float[] lab = new float[3];
        lab(r, g, b, lab);
        return lab[0];
    }

    public static float lightness(int rgb) {
        return lightness(red(rgb), green(rgb), blue(rgb));
    }

    private static double linear(float c) {
        return c <= 0.04045F ? c / 12.92D : Math.pow((c + 0.055D) / 1.055D, 2.4D);
    }

    private static double labF(double t) {
        return t > 216D / 24389D ? Math.cbrt(t) : (24389D / 27D * t + 16D) / 116D;
    }
}
