package com.flameforge.essentialcraft5.shim.curios.api.type.inventory;

import java.util.Map;

import net.minecraft.core.NonNullList;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.entity.ai.attributes.AttributeModifier;

public interface ICurioStacksHandler {
    String getIdentifier();

    int getSlots();

    IDynamicStackHandler getStacks();

    IDynamicStackHandler getCosmeticStacks();

    Map<ResourceLocation, AttributeModifier> getModifiers();

    void addTransientModifier(AttributeModifier modifier);

    void removeModifier(ResourceLocation id);

    default NonNullList<Boolean> getActiveStates() {
        return NonNullList.withSize(getSlots(), true);
    }

    default NonNullList<Boolean> getRenders() {
        return NonNullList.withSize(getSlots(), true);
    }
}
