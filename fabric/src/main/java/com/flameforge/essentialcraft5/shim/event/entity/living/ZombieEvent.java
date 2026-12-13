package com.flameforge.essentialcraft5.shim.event.entity.living;

import com.flameforge.essentialcraft5.shim.event.entity.EntityEvent;
import com.flameforge.essentialcraft5.shim.eventbus.api.Event;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.monster.Zombie;
import net.minecraft.world.level.Level;

public class ZombieEvent extends EntityEvent {
    public ZombieEvent(Zombie zombie) {
        super(zombie);
    }

    @Override
    public Zombie getEntity() {
        return (Zombie) super.getEntity();
    }

    @Event.HasResult
    public static class SummonAidEvent extends ZombieEvent {
        private final Level level;
        private final int x;
        private final int y;
        private final int z;
        private final LivingEntity attacker;
        private final double chance;
        private Zombie customAid;

        public SummonAidEvent(Zombie zombie, Level level, int x, int y, int z, LivingEntity attacker, double chance) {
            super(zombie);
            this.level = level;
            this.x = x;
            this.y = y;
            this.z = z;
            this.attacker = attacker;
            this.chance = chance;
        }

        public Level getLevel() {
            return level;
        }

        public int getX() {
            return x;
        }

        public int getY() {
            return y;
        }

        public int getZ() {
            return z;
        }

        public LivingEntity getAttacker() {
            return attacker;
        }

        public double getSummonChance() {
            return chance;
        }

        public Zombie getCustomSummonedAid() {
            return customAid;
        }

        public void setCustomSummonedAid(Zombie zombie) {
            customAid = zombie;
        }
    }
}
