package com.flameforge.essentialcraft5.block;

import it.unimi.dsi.fastutil.longs.Long2LongOpenHashMap;

// 客户端每 tick 在玩家周围抽 667 × 2 个位置调 animateTick，离玩家两三格的方块每 tick 约 10%~15% 被抽中；原作每次冒 48 / 50 个粒子。
// 加了冷却后一个悬浮器每秒至多 12 个、散射器至多 10 个。纯数据、不引用客户端类，两端都能加载，GameTest 直接测。
// 表满时清掉过了冷却的，清完还满就整表清空，最多让几格提前冒一次。游戏时间倒退只会是换了存档，当作过了冷却。
// 只在客户端主线程用，不加锁。
public final class ParticleCooldown {

    public static final int COOLDOWN_TICKS = 20;
    public static final int PRUNE_SIZE = 512;

    private static final long NEVER = Long.MIN_VALUE;

    private final Long2LongOpenHashMap last = new Long2LongOpenHashMap();

    public ParticleCooldown() {
        last.defaultReturnValue(NEVER);
    }

    public boolean tryFire(long posKey, long gameTime) {
        long previous = last.get(posKey);
        if (previous != NEVER && gameTime >= previous && gameTime - previous < COOLDOWN_TICKS) {
            return false;
        }
        if (previous == NEVER && last.size() >= PRUNE_SIZE) {
            prune(gameTime);
        }
        last.put(posKey, gameTime);
        return true;
    }

    public int size() {
        return last.size();
    }

    public void clear() {
        last.clear();
    }

    private void prune(long gameTime) {
        last.long2LongEntrySet().removeIf(entry -> gameTime < entry.getLongValue() || gameTime - entry.getLongValue() >= COOLDOWN_TICKS);
        if (last.size() >= PRUNE_SIZE) {
            last.clear();
        }
    }
}
