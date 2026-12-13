package com.flameforge.essentialcraft5.shim.client.event;

import com.flameforge.essentialcraft5.shim.bus.api.Event;
import net.minecraft.world.entity.player.Player;

public final class ComputeFovModifierEvent extends Event {
    private final Player player;
    private float modifier;

    public ComputeFovModifierEvent(Player player, float modifier) {
        this.player = player;
        this.modifier = modifier;
    }

    public Player getPlayer() {
        return player;
    }

    public float getNewFovModifier() {
        return modifier;
    }

    public void setNewFovModifier(float modifier) {
        this.modifier = modifier;
    }
}
