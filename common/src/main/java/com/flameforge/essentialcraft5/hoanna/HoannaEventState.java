package com.flameforge.essentialcraft5.hoanna;

import com.flameforge.essentialcraft5.hoanna.event.HoannaEvent;

import java.util.Arrays;

// 纯数据，两端都能加载，GameTest 直接测；只在客户端主线程用。
// 同一事件重发（换维度、重生）只校正时间不重新淡入；停了又马上开始时取两者较大值，画面不跳。
public final class HoannaEventState {

    // 客户端与服务端 gameTime 的同步误差，加上包在路上的时间
    public static final int RESYNC_TOLERANCE = 40;

    private static final int SLOTS = HoannaEvent.values().length;

    private HoannaEvent current = HoannaEvent.NONE;
    private long start;
    private long end;
    private long visibleFrom;
    private final float[] stopFrom = new float[SLOTS];
    private final long[] stoppedAt = new long[SLOTS];

    public void accept(HoannaEvent event, int remaining, int total, long now) {
        if (event.isNone() || total <= 0) {
            stopCurrent(now);
            return;
        }
        long newStart = now - (total - Math.max(0, Math.min(remaining, total)));
        long newEnd = newStart + total;
        if (event == current && Math.abs(newStart - start) <= RESYNC_TOLERANCE && Math.abs(newEnd - end) <= RESYNC_TOLERANCE) {
            start = newStart;
            end = newEnd;
            return;
        }
        stopCurrent(now);
        current = event;
        start = newStart;
        end = newEnd;
        visibleFrom = now;
    }

    // 不淡出：换了世界，画面本来就整个换了
    public void clear() {
        current = HoannaEvent.NONE;
        start = end = visibleFrom = 0L;
        Arrays.fill(stopFrom, 0F);
        Arrays.fill(stoppedAt, 0L);
    }

    private void stopCurrent(long now) {
        if (current.isNone()) {
            return;
        }
        int slot = current.id();
        float value = fade(current, now);
        stopFrom[slot] = value;
        stoppedAt[slot] = now;
        current = HoannaEvent.NONE;
    }

    public float fade(HoannaEvent event, double t) {
        if (event.isNone()) {
            return 0F;
        }
        int slot = event.id();
        float stopping = HoannaFade.stopping(stopFrom[slot], t, stoppedAt[slot]);
        float active = event == current ? HoannaFade.active(event, t, start, end, visibleFrom) : 0F;
        return Math.max(active, stopping);
    }

    // 停止后淡出期间已经是 NONE，要画淡出得对每种事件调 fade
    public HoannaEvent current() {
        return current;
    }

    public long start() {
        return start;
    }

    public long end() {
        return end;
    }

    public int remaining(long now) {
        return current.isNone() ? 0 : (int) Math.max(0L, Math.min(Integer.MAX_VALUE, end - now));
    }

    public int total() {
        return current.isNone() ? 0 : (int) Math.min(Integer.MAX_VALUE, end - start);
    }
}
