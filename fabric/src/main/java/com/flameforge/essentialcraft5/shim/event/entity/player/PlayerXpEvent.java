package com.flameforge.essentialcraft5.shim.event.entity.player;

import com.flameforge.essentialcraft5.shim.bus.api.ICancellableEvent;
import net.minecraft.world.entity.ExperienceOrb;
import net.minecraft.world.entity.player.Player;

public abstract class PlayerXpEvent extends PlayerEvent {
    public PlayerXpEvent(Player player) {
        super(player);
    }

    public static class PickupXp extends PlayerXpEvent implements ICancellableEvent {
        private final ExperienceOrb orb;

        public PickupXp(Player player, ExperienceOrb orb) {
            super(player);
            this.orb = orb;
        }

        public ExperienceOrb getOrb() {
            return orb;
        }
    }
}
