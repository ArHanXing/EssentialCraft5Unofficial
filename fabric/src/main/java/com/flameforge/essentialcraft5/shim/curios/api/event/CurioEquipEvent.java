package com.flameforge.essentialcraft5.shim.curios.api.event;

import com.flameforge.essentialcraft5.shim.curios.api.SlotContext;
import com.flameforge.essentialcraft5.shim.event.entity.living.LivingEvent;
import com.flameforge.essentialcraft5.shim.eventbus.api.Event;
import net.minecraft.world.item.ItemStack;

@Event.HasResult
public final class CurioEquipEvent extends LivingEvent {
    private final ItemStack stack;
    private final SlotContext context;

    public CurioEquipEvent(ItemStack stack, SlotContext context) {
        super(context.entity());
        this.stack = stack;
        this.context = context;
    }

    public ItemStack getStack() {
        return stack;
    }

    public SlotContext getSlotContext() {
        return context;
    }
}
