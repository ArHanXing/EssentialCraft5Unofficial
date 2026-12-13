package com.flameforge.essentialcraft5.item.armor;

import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.entity.player.Player;
import net.minecraftforge.eventbus.api.Event;

// 纯 Forge 上扣过电当场发；混合端等这一下的 LivingDamageEvent 到了、真扣过电再发，领地拦下的、被盾牌整下挡掉的不发。
// 数都是 LivingHurtEvent LOW 那一刻的：incoming 是 η 翻倍以后的，η 多出来的那一半全算在 remaining 里。
public class MRUShieldAbsorbedEvent extends Event {

    private final Player player;
    private final DamageSource source;
    private final float incoming;
    private final float absorbed;
    private final float remaining;

    public MRUShieldAbsorbedEvent(Player player, DamageSource source, float incoming, float absorbed, float remaining) {
        this.player = player;
        this.source = source;
        this.incoming = incoming;
        this.absorbed = absorbed;
        this.remaining = remaining;
    }

    public Player getPlayer() {
        return player;
    }

    public DamageSource getSource() {
        return source;
    }

    public float getIncoming() {
        return incoming;
    }

    public float getAbsorbed() {
        return absorbed;
    }

    public float getRemaining() {
        return remaining;
    }

    public boolean isWhole() {
        return remaining <= 0F;
    }
}
