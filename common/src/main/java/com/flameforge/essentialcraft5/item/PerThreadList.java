package com.flameforge.essentialcraft5.item;

import java.util.ArrayList;
import java.util.Collection;
import java.util.List;
import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;

// 几个维度的 tick 同时在不同线程上跑时，各线程只碰自己那张，不用加锁，也不会被别的线程清掉还没用上的记录。
// drain、clear、all 要看到所有线程的表，只在世界 tick 之外调（ServerTickEvent、停服、玩家动作）。
public final class PerThreadList<E> {

    private final Map<Thread, List<E>> byThread = new ConcurrentHashMap<>();

    public List<E> mine() {
        Thread thread = Thread.currentThread();
        List<E> list = byThread.get(thread);
        return list != null ? list : byThread.computeIfAbsent(thread, key -> new ArrayList<>());
    }

    public Collection<List<E>> all() {
        return byThread.values();
    }

    public boolean isEmpty() {
        for (List<E> list : byThread.values()) {
            if (!list.isEmpty()) {
                return false;
            }
        }
        return true;
    }

    public int size() {
        int size = 0;
        for (List<E> list : byThread.values()) {
            size += list.size();
        }
        return size;
    }

    public List<E> drain() {
        List<E> out = new ArrayList<>();
        for (List<E> list : byThread.values()) {
            if (!list.isEmpty()) {
                out.addAll(list);
                list.clear();
            }
        }
        forgetDeadThreads();
        return out;
    }

    public void clear() {
        for (List<E> list : byThread.values()) {
            list.clear();
        }
        forgetDeadThreads();
    }

    private void forgetDeadThreads() {
        if (byThread.size() > 1) {
            byThread.keySet().removeIf(thread -> !thread.isAlive());
        }
    }
}
