package com.flameforge.essentialcraft5.shim.common;

import java.util.Collection;
import java.util.Collections;
import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;

public final class ItemAbility {
    private static final Map<String, ItemAbility> ACTIONS = new ConcurrentHashMap<>();
    private final String name;

    private ItemAbility(String name) {
        this.name = name;
    }

    public static ItemAbility get(String name) {
        return ACTIONS.computeIfAbsent(name, ItemAbility::new);
    }

    public static Collection<ItemAbility> getActions() {
        return Collections.unmodifiableCollection(ACTIONS.values());
    }

    public String name() {
        return name;
    }

    @Override
    public String toString() {
        return "ItemAbility[" + name + "]";
    }
}
