package com.flameforge.essentialcraft5.gun;

import com.flameforge.essentialcraft5.network.S2CGunMatrixHitPacket;

import java.util.HashMap;
import java.util.Map;
import java.util.UUID;

// 限频：加特林预转完每刻一发，不许每发都发包。同一目标两次特效至少隔 TARGET_INTERVAL_TICKS 刻，被打的人屏幕晕影每秒不超过 3 次；
// 全服每刻至多 MAX_PER_TICK 个，防一发穿透一排玩家。被限掉的只是特效，矩阵损伤照加。
// 客户端另有一道同样的限频兜底，网络卡顿时几个包会挤在同一刻到。
public final class GunMatrixFx {

    public static final int TARGET_INTERVAL_TICKS = 10;
    public static final int MAX_PER_TICK = 8;
    private static final float MEDIUM_DAMAGE = 10F;
    private static final float HEAVY_DAMAGE = 30F;

    static final Throttle SERVER = new Throttle();

    public static final RayShot.MatrixFxSink PACKET = (target, intensity) -> {
        if (SERVER.tryAcquire(target.getUUID(), target.server.getTickCount())) {
            S2CGunMatrixHitPacket.sendAround(target, intensity);
        }
    };

    private GunMatrixFx() {
    }

    // 三档大约对应加特林、入门手枪、恶魔狙击的伤害量级
    public static int intensity(float gunDamage) {
        if (gunDamage >= HEAVY_DAMAGE) {
            return 3;
        }
        return gunDamage >= MEDIUM_DAMAGE ? 2 : 1;
    }

    // GameTest 自己 new 一个测，正式的那个在多个测试并行时会互相占预算
    public static final class Throttle {
        private static final int PRUNE_THRESHOLD = 512;
        private final Map<UUID, Integer> last = new HashMap<>();
        private int budgetTick = Integer.MIN_VALUE;
        private int used;

        public boolean tryAcquire(UUID target, int tick) {
            if (tick != budgetTick) {
                budgetTick = tick;
                used = 0;
            }
            if (used >= MAX_PER_TICK) {
                return false;
            }
            Integer previous = last.get(target);
            // 刻数比记录还小（服务器重启、刻数从 0 重新算）的当过期
            if (previous != null && tick - previous >= 0 && tick - previous < TARGET_INTERVAL_TICKS) {
                return false;
            }
            if (last.size() >= PRUNE_THRESHOLD) {
                last.values().removeIf(at -> tick - at < 0 || tick - at >= TARGET_INTERVAL_TICKS);
            }
            last.put(target, tick);
            used++;
            return true;
        }
    }
}
