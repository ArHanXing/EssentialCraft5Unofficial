package com.flameforge.essentialcraft5.shim.client.event;

import java.util.List;

import com.flameforge.essentialcraft5.shim.bus.api.Event;
import com.flameforge.essentialcraft5.shim.bus.api.ICancellableEvent;
import com.mojang.datafixers.util.Either;
import net.minecraft.network.chat.FormattedText;
import net.minecraft.world.inventory.tooltip.TooltipComponent;
import net.minecraft.world.item.ItemStack;

public abstract class RenderTooltipEvent extends Event {
    public static final class GatherComponents extends Event implements ICancellableEvent {
        private final ItemStack stack;
        private final List<Either<FormattedText, TooltipComponent>> elements;

        public GatherComponents(ItemStack stack, List<Either<FormattedText, TooltipComponent>> elements) {
            this.stack = stack;
            this.elements = elements;
        }

        public ItemStack getItemStack() {
            return stack;
        }

        public List<Either<FormattedText, TooltipComponent>> getTooltipElements() {
            return elements;
        }
    }
}
