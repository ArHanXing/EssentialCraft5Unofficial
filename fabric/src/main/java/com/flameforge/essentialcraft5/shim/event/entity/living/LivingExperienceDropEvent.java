package com.flameforge.essentialcraft5.shim.event.entity.living;

import com.flameforge.essentialcraft5.shim.bus.api.ICancellableEvent;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.player.Player;

public class LivingExperienceDropEvent extends LivingEvent implements ICancellableEvent {
    private final Player attackingPlayer;
    private final int original;
    private int dropped;

    public LivingExperienceDropEvent(LivingEntity entity, Player attackingPlayer, int originalExperience) {
        super(entity);
        this.attackingPlayer = attackingPlayer;
        original = originalExperience;
        dropped = originalExperience;
    }

    public Player getAttackingPlayer() {
        return attackingPlayer;
    }

    public int getOriginalExperience() {
        return original;
    }

    public int getDroppedExperience() {
        return dropped;
    }

    public void setDroppedExperience(int amount) {
        dropped = amount;
    }
}
