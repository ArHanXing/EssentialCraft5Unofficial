package com.flameforge.essentialcraft5.shim.curios.api.event;

import com.flameforge.essentialcraft5.shim.common.util.TriState;
import com.flameforge.essentialcraft5.shim.curios.api.SlotContext;
import com.flameforge.essentialcraft5.shim.event.entity.living.LivingEvent;
import net.minecraft.world.item.ItemStack;

public final class CurioCanEquipEvent extends LivingEvent {
    private final ItemStack stack;
    private final SlotContext context;
    private TriState result = TriState.DEFAULT;

    public CurioCanEquipEvent(ItemStack stack, SlotContext context) {
        super(context.entity());
        this.stack = stack;
        this.context = context;
    }

    public TriState getEquipResult() {
        return result;
    }

    public void setEquipResult(TriState result) {
        this.result = result;
    }

    public ItemStack getStack() {
        return stack;
    }

    public SlotContext getSlotContext() {
        return context;
    }
}
