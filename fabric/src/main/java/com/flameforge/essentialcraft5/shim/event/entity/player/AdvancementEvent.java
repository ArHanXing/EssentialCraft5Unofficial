package com.flameforge.essentialcraft5.shim.event.entity.player;

import net.minecraft.advancements.Advancement;
import net.minecraft.world.entity.player.Player;

public class AdvancementEvent extends PlayerEvent {
    private final Advancement advancement;

    public AdvancementEvent(Player player, Advancement advancement) {
        super(player);
        this.advancement = advancement;
    }

    public Advancement getAdvancement() {
        return advancement;
    }

    public static class AdvancementEarnEvent extends AdvancementEvent {
        public AdvancementEarnEvent(Player player, Advancement advancement) {
            super(player, advancement);
        }
    }
}
