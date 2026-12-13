package com.flameforge.essentialcraft5.shim.curios.api.event;

import com.flameforge.essentialcraft5.shim.event.entity.living.LivingEvent;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.item.ItemStack;

public final class CurioChangeEvent extends LivingEvent {
    private final String identifier;
    private final int slotIndex;
    private final ItemStack from;
    private final ItemStack to;

    public CurioChangeEvent(LivingEntity wearer, String identifier, int slotIndex, ItemStack from, ItemStack to) {
        super(wearer);
        this.identifier = identifier;
        this.slotIndex = slotIndex;
        this.from = from;
        this.to = to;
    }

    public String getIdentifier() {
        return identifier;
    }

    public int getSlotIndex() {
        return slotIndex;
    }

    public ItemStack getFrom() {
        return from;
    }

    public ItemStack getTo() {
        return to;
    }
}
