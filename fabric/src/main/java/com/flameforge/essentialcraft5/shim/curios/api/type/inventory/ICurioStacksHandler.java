package com.flameforge.essentialcraft5.shim.curios.api.type.inventory;

import java.util.Map;
import java.util.UUID;

import net.minecraft.core.NonNullList;
import net.minecraft.world.entity.ai.attributes.AttributeModifier;

public interface ICurioStacksHandler {
    String getIdentifier();

    int getSlots();

    IDynamicStackHandler getStacks();

    IDynamicStackHandler getCosmeticStacks();

    Map<UUID, AttributeModifier> getModifiers();

    void addTransientModifier(AttributeModifier modifier);

    void removeModifier(UUID id);

    default NonNullList<Boolean> getRenders() {
        return NonNullList.withSize(getSlots(), true);
    }
}
