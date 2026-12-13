package com.flameforge.essentialcraft5.shim.core.wire;

import com.flameforge.essentialcraft5.shim.common.CommonHooks;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.entity.Entity;

import java.util.function.Supplier;

public final class TravelGate {
    private record Crossing(Entity entity, ServerLevel target) {
    }

    private static final ThreadLocal<Crossing> CURRENT = new ThreadLocal<>();

    private TravelGate() {
    }

    public static <T> T run(Entity entity, ServerLevel target, T denied, Supplier<T> change) {
        Crossing previous = CURRENT.get();
        if (entity.level() == target ||
                previous != null && previous.entity() == entity && previous.target() == target) {
            return change.get();
        }
        if (!CommonHooks.onTravelToDimension(entity, target.dimension())) {
            return denied;
        }
        // 原版的传送重载会相互调用，同一次跨界只询问一次。
        CURRENT.set(new Crossing(entity, target));
        try {
            return change.get();
        } finally {
            if (previous == null) {
                CURRENT.remove();
            } else {
                CURRENT.set(previous);
            }
        }
    }
}
