package com.flameforge.essentialcraft5.shim.common;

import java.util.Collection;
import java.util.Collections;
import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;

public record ToolAction(String name) {
    private static final Map<String, ToolAction> ACTIONS = new ConcurrentHashMap<>();

    public static ToolAction get(String name) {
        return ACTIONS.computeIfAbsent(name, ToolAction::new);
    }

    public static Collection<ToolAction> getActions() {
        return Collections.unmodifiableCollection(ACTIONS.values());
    }

    @Override
    public String toString() {
        return "ToolAction[" + name + "]";
    }
}
