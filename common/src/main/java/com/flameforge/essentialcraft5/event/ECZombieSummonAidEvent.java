package com.flameforge.essentialcraft5.event;

import net.minecraft.world.entity.monster.Zombie;
import net.neoforged.bus.api.ICancellableEvent;
import net.neoforged.neoforge.event.entity.living.LivingEvent;

// 顶替 Forge 的 ZombieEvent.SummonAidEvent：取消就是这一下不叫增援，同原来的 DENY。
// 在 super.hurt 已返回真、有攻击目标之后发；增援在同一次 hurt 里同步生成，finalizeSpawn 的类型是 REINFORCEMENT。
public class ECZombieSummonAidEvent extends LivingEvent implements ICancellableEvent {

    public ECZombieSummonAidEvent(Zombie zombie) {
        super(zombie);
    }

    @Override
    public Zombie getEntity() {
        return (Zombie) super.getEntity();
    }
}
