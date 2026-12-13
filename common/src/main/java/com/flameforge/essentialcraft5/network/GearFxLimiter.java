package com.flameforge.essentialcraft5.network;

import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.phys.Vec3;

import java.util.Collections;
import java.util.Map;
import java.util.WeakHashMap;

// 冷却配成 0、或者一刻里被打好几下时，画面合成一次就够，不让包跟着刷。只在服务端主线程用
public final class GearFxLimiter {

    private static final Map<Entity, long[]> LAST = Collections.synchronizedMap(new WeakHashMap<>());

    private GearFxLimiter() {
    }

    public static boolean send(ServerLevel level, GearFx type, Entity entity, Vec3 pos, float param, int minGap) {
        long now = level.getGameTime();
        long[] last = LAST.computeIfAbsent(entity, e -> new long[GearFx.values().length]);
        int i = type.ordinal();
        if (last[i] != 0L && now >= last[i] && now - last[i] < minGap) {
            return false;
        }
        last[i] = now == 0L ? 1L : now;
        S2CGearFxPacket.sendAround(level, type, entity, pos, param);
        return true;
    }
}
