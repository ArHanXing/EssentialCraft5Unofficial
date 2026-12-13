package com.flameforge.essentialcraft5.client.builder;

// 不引用任何游戏类，专用服的 GameTest 也能直接调（BuilderFlightMathTests）；时间单位都是客户端刻，可以带小数
public final class BuilderFlightMath {

    public static final double FLIGHT_TICKS = 10D;
    public static final double WAIT_MAX = 10D;
    /** 收到收尾包时格子里还没方块的，先等几刻再判断（最后一批真放和收尾包同一刻发，方块变化下一刻才同步过来） */
    public static final double END_GRACE = 2D;
    public static final double SETTLE_TICKS = 2D;
    public static final double CONDENSE_TICKS = 4D;
    public static final double BACK_MIN = 6D;
    public static final double BACK_MAX = 14D;
    public static final double START_SCALE = 0.4D;
    public static final double FLASH_DISTANCE = 64D;
    public static final double CULL_DISTANCE = 128D;
    private static final int[] CAPACITY_BY_TIER = {24, 64, 128};
    public static final double BREAK_TICKS = 7D;
    // 头几刻只抖不缩，让人先看清是这一块要碎
    public static final double BREAK_HOLD_TICKS = 1.5D;

    public static final int FLYING = 0;
    public static final int LAND = 1;
    public static final int HOVER = 2;
    public static final int SHATTER = 3;

    public static final int RANGE_FLY = 0;
    public static final int RANGE_FLASH = 1;
    public static final int RANGE_NONE = 2;

    private BuilderFlightMath() {
    }

    public static int capacity(int configured, int tier) {
        if (configured > 0) {
            return configured;
        }
        return CAPACITY_BY_TIER[Math.max(0, Math.min(CAPACITY_BY_TIER.length - 1, tier))];
    }

    public static int launchesPerTick(int capacity) {
        return Math.max(1, capacity / 4);
    }

    public static int range(double distanceSqr) {
        if (distanceSqr >= CULL_DISTANCE * CULL_DISTANCE) {
            return RANGE_NONE;
        }
        return distanceSqr >= FLASH_DISTANCE * FLASH_DISTANCE ? RANGE_FLASH : RANGE_FLY;
    }

    public static double landAt(double received, int lead, int i, int n) {
        return received + Math.max(0, lead) + (n <= 0 ? 0D : (double) i / n);
    }

    public static double launchAt(double received, double landAt) {
        double flight = Math.min(FLIGHT_TICKS, Math.max(1D, landAt - received));
        return landAt - flight;
    }

    public static double breakScale(double elapsed) {
        if (elapsed <= BREAK_HOLD_TICKS) {
            return 1D;
        }
        double k = clamp((elapsed - BREAK_HOLD_TICKS) / (BREAK_TICKS - BREAK_HOLD_TICKS), 0D, 1D);
        return 1D - k * k;
    }

    public static float breakTint(double elapsed) {
        return (float) (0.8D * clamp(elapsed / BREAK_TICKS, 0D, 1D));
    }

    public static double breakJitter(double elapsed) {
        return 0.05D * (1D - clamp(elapsed / BREAK_TICKS, 0D, 1D));
    }

    public static double backTicks(int lead) {
        return Math.max(BACK_MIN, Math.min(BACK_MAX, lead));
    }

    public static double progress(double now, double launchAt, double landAt) {
        double span = landAt - launchAt;
        if (span <= 1.0E-6D) {
            return now >= landAt ? 1D : 0D;
        }
        return clamp((now - launchAt) / span, 0D, 1D);
    }

    public static double apexLift(double distance) {
        return 0.3D * distance + 1D;
    }

    public static void bezier(double fx, double fy, double fz, double tx, double ty, double tz, double t, double[] out, int off) {
        double dx = tx - fx;
        double dy = ty - fy;
        double dz = tz - fz;
        double lift = apexLift(Math.sqrt(dx * dx + dy * dy + dz * dz));
        double mx = (fx + tx) * 0.5D;
        double my = (fy + ty) * 0.5D + lift;
        double mz = (fz + tz) * 0.5D;
        double k = 1D - t;
        double a = k * k;
        double b = 2D * k * t;
        double c = t * t;
        out[off] = a * fx + b * mx + c * tx;
        out[off + 1] = a * fy + b * my + c * ty;
        out[off + 2] = a * fz + b * mz + c * tz;
    }

    public static double arcLength(double fx, double fy, double fz, double tx, double ty, double tz) {
        double[] p = new double[6];
        bezier(fx, fy, fz, tx, ty, tz, 0D, p, 0);
        double total = 0D;
        for (int i = 1; i <= 16; i++) {
            int cur = (i & 1) * 3;
            int prev = 3 - cur;
            bezier(fx, fy, fz, tx, ty, tz, i / 16D, p, cur);
            double dx = p[cur] - p[prev];
            double dy = p[cur + 1] - p[prev + 1];
            double dz = p[cur + 2] - p[prev + 2];
            total += Math.sqrt(dx * dx + dy * dy + dz * dz);
        }
        return total;
    }

    public static double trailTail(double head, double pathLength, double length) {
        if (pathLength <= 1.0E-6D) {
            return head;
        }
        return Math.max(0D, head - length / pathLength);
    }

    public static double easeOutCubic(double t) {
        double k = 1D - clamp(t, 0D, 1D);
        return 1D - k * k * k;
    }

    public static double pathParam(double progress) {
        return easeOutCubic(progress);
    }

    public static double grow(double progress) {
        return START_SCALE + (1D - START_SCALE) * easeOutCubic(progress);
    }

    public static final double NEAR_HIDE = 1.0D;
    public static final double NEAR_FULL = 5.0D;

    // 杖尖离眼睛不到 1 格，铺的范围又常在脚边，方块刚出手、从头顶和镜头前横穿时按原大小画会挡住大半个画面
    public static double nearCamera(double distance) {
        double t = clamp((distance - NEAR_HIDE) / (NEAR_FULL - NEAR_HIDE), 0D, 1D);
        return t * t * (3D - 2D * t);
    }

    public static double spin(double age, double duration) {
        double turn = duration - SETTLE_TICKS;
        if (turn <= 1.0E-6D) {
            return 0D;
        }
        double s = clamp(age / turn, 0D, 1D);
        return Math.PI * (1D - s * s * (3D - 2D * s));
    }

    public static double endCheckAt(double now, boolean present) {
        return present ? -1D : now + END_GRACE;
    }

    public static int settle(double now, double landAt, boolean present, double endCheckAt) {
        if (endCheckAt >= 0D && now >= endCheckAt && !present) {
            return SHATTER;
        }
        if (now < landAt) {
            return FLYING;
        }
        if (present) {
            return LAND;
        }
        return now - landAt >= WAIT_MAX ? SHATTER : HOVER;
    }

    public static double clamp(double v, double lo, double hi) {
        return v < lo ? lo : Math.min(v, hi);
    }
}
