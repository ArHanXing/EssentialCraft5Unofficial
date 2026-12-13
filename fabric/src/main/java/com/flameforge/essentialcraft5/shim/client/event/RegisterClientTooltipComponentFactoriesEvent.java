package com.flameforge.essentialcraft5.shim.client.event;

import java.util.function.Function;

import com.flameforge.essentialcraft5.shim.eventbus.api.Event;
import net.fabricmc.fabric.api.client.rendering.v1.TooltipComponentCallback;
import net.minecraft.client.gui.screens.inventory.tooltip.ClientTooltipComponent;
import net.minecraft.world.inventory.tooltip.TooltipComponent;

public final class RegisterClientTooltipComponentFactoriesEvent extends Event {
    public <T extends TooltipComponent> void register(Class<T> type, Function<? super T, ? extends ClientTooltipComponent> factory) {
        TooltipComponentCallback.EVENT.register(component -> type.isInstance(component) ? factory.apply(type.cast(component)) : null);
    }
}
