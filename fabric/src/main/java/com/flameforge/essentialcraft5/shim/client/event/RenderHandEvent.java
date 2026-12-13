package com.flameforge.essentialcraft5.shim.client.event;

import com.flameforge.essentialcraft5.shim.eventbus.api.Cancelable;
import com.flameforge.essentialcraft5.shim.eventbus.api.Event;
import net.minecraft.world.InteractionHand;

@Cancelable
public final class RenderHandEvent extends Event {
    private final InteractionHand hand;

    public RenderHandEvent(InteractionHand hand) {
        this.hand = hand;
    }

    public InteractionHand getHand() {
        return hand;
    }
}
