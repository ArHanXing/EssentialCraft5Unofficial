package com.flameforge.essentialcraft5.shim.event.tick;

import com.flameforge.essentialcraft5.shim.event.entity.player.PlayerEvent;
import net.minecraft.world.entity.player.Player;

public abstract class PlayerTickEvent extends PlayerEvent {
    protected PlayerTickEvent(Player player) {
        super(player);
    }

    public static final class Pre extends PlayerTickEvent {
        public Pre(Player player) {
            super(player);
        }
    }

    public static final class Post extends PlayerTickEvent {
        public Post(Player player) {
            super(player);
        }
    }
}
