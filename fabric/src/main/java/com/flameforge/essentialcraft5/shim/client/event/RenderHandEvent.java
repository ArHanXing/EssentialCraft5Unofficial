package com.flameforge.essentialcraft5.shim.client.event;

import com.flameforge.essentialcraft5.shim.bus.api.Event;
import com.flameforge.essentialcraft5.shim.bus.api.ICancellableEvent;
import net.minecraft.world.InteractionHand;

public final class RenderHandEvent extends Event implements ICancellableEvent {
    private final InteractionHand hand;

    public RenderHandEvent(InteractionHand hand) {
        this.hand = hand;
    }

    public InteractionHand getHand() {
        return hand;
    }
}
