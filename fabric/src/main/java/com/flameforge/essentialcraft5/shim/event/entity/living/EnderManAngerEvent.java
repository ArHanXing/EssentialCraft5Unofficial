package com.flameforge.essentialcraft5.shim.event.entity.living;

import com.flameforge.essentialcraft5.shim.bus.api.ICancellableEvent;
import net.minecraft.world.entity.monster.EnderMan;
import net.minecraft.world.entity.player.Player;

public class EnderManAngerEvent extends LivingEvent implements ICancellableEvent {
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
