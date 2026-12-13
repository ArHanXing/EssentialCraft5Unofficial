package com.flameforge.essentialcraft5.shim.event.entity.living;

import com.flameforge.essentialcraft5.shim.eventbus.api.Cancelable;
import net.minecraft.world.entity.monster.EnderMan;
import net.minecraft.world.entity.player.Player;

@Cancelable
public class EnderManAngerEvent extends LivingEvent {
    private final Player player;

    public EnderManAngerEvent(EnderMan enderman, Player player) {
        super(enderman);
        this.player = player;
    }

    @Override
    public EnderMan getEntity() {
        return (EnderMan) super.getEntity();
    }

    public Player getPlayer() {
        return player;
    }
}
