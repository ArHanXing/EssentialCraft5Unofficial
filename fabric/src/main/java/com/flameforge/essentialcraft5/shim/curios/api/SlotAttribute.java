package com.flameforge.essentialcraft5.shim.curios.api;

import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;

import net.minecraft.world.entity.ai.attributes.Attribute;

public final class SlotAttribute extends Attribute {
    private static final Map<String, SlotAttribute> BY_SLOT = new ConcurrentHashMap<>();
    private final String identifier;

    private SlotAttribute(String identifier) {
        super("curios.identifier." + identifier, 0.0);
        this.identifier = identifier;
    }

    public static SlotAttribute getOrCreate(String identifier) {
        return BY_SLOT.computeIfAbsent(identifier, SlotAttribute::new);
    }

    public String getIdentifier() {
        return identifier;
    }
}
