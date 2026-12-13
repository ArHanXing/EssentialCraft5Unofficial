package com.flameforge.essentialcraft5.hoanna;

import net.minecraft.server.MinecraftServer;

import java.lang.ref.WeakReference;

// 全服共用：几处同一刻都在找时排着队用，不叠加。一个群系采样约 7~8 µs，256 个约 2 ms。
// 结构预测每算一列噪声（约 3 ms）就看一次表，所以那一刻最多超出时间预算一列；几个世界可能同一刻来取，取和记账各自是原子的。
public final class HoannaSearchBudget {

    public static final int POINTS_PER_TICK = 256;
    // 慢一些的机器上点数没用完也停
    public static final long NANOS_PER_TICK = 2_000_000L;

    private static WeakReference<MinecraftServer> server = new WeakReference<>(null);
    private static int tick = -1;
    private static int points;
    private static long nanos;

    public record Grant(int points, long nanos) {

        public boolean empty() {
            return points <= 0;
        }
    }

    private HoannaSearchBudget() {
    }

    // 只看不扣，用完按实际调 charge 记账
    public static synchronized Grant take(MinecraftServer current) {
        int now = current.getTickCount();
        if (server.get() != current || tick != now) {
            server = new WeakReference<>(current);
            tick = now;
            points = POINTS_PER_TICK;
            nanos = NANOS_PER_TICK;
        }
        return new Grant(nanos > 0L ? Math.max(0, points) : 0, nanos);
    }

    public static synchronized void charge(int used, long spent) {
        points -= Math.max(0, used);
        nanos -= Math.max(0L, spent);
    }

    public static synchronized void resetForTest(MinecraftServer current, int setPoints, long setNanos) {
        server = new WeakReference<>(current);
        tick = current.getTickCount();
        points = setPoints;
        nanos = setNanos;
    }
}
