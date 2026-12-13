package com.flameforge.essentialcraft5.shim.capabilities;

import net.minecraft.core.BlockPos;
import net.minecraft.world.level.Level;

import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.CopyOnWriteArrayList;

public final class CapabilityListeners {
    public interface Access {
        CapabilityListeners ec5$capabilityListeners();
    }

    private final Map<BlockPos, CopyOnWriteArrayList<ICapabilityInvalidationListener>> listeners = new ConcurrentHashMap<>();

    public static CapabilityListeners of(Level level) {
        return ((Access) level).ec5$capabilityListeners();
    }

    public void register(BlockPos pos, ICapabilityInvalidationListener listener) {
        listeners.compute(pos.immutable(), (key, current) -> {
            if (current == null) {
                current = new CopyOnWriteArrayList<>();
            }
            current.addIfAbsent(listener);
            return current;
        });
    }

    public void invalidate(BlockPos pos) {
        var observers = listeners.get(pos);
        if (observers == null) {
            return;
        }
        for (var observer : observers) {
            if (!observer.onInvalidate()) {
                observers.remove(observer);
            }
        }
        if (observers.isEmpty()) {
            listeners.computeIfPresent(pos, (key, current) -> current.isEmpty() ? null : current);
        }
    }
}
