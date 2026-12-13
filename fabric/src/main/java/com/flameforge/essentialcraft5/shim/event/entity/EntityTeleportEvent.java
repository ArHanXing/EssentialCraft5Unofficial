package com.flameforge.essentialcraft5.shim.event.entity;

import com.flameforge.essentialcraft5.shim.bus.api.ICancellableEvent;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.projectile.ThrownEnderpearl;
import net.minecraft.world.phys.HitResult;

public class EntityTeleportEvent extends EntityEvent implements ICancellableEvent {
    private double targetX;
    private double targetY;
    private double targetZ;

    public EntityTeleportEvent(Entity entity, double targetX, double targetY, double targetZ) {
        super(entity);
        this.targetX = targetX;
        this.targetY = targetY;
        this.targetZ = targetZ;
    }

    public double getTargetX() {
        return targetX;
    }

    public void setTargetX(double x) {
        targetX = x;
    }

    public double getTargetY() {
        return targetY;
    }

    public void setTargetY(double y) {
        targetY = y;
    }

    public double getTargetZ() {
        return targetZ;
    }

    public void setTargetZ(double z) {
        targetZ = z;
    }

    public static class EnderEntity extends EntityTeleportEvent {
        public EnderEntity(LivingEntity entity, double x, double y, double z) {
            super(entity, x, y, z);
        }

        public LivingEntity getEntityLiving() {
            return (LivingEntity) getEntity();
        }
    }

    public static class EnderPearl extends EntityTeleportEvent {
        private final ThrownEnderpearl pearl;
        private final HitResult hit;
        private float attackDamage;

        public EnderPearl(ServerPlayer player, double x, double y, double z, ThrownEnderpearl pearl,
                          float attackDamage, HitResult hit) {
            super(player, x, y, z);
            this.pearl = pearl;
            this.attackDamage = attackDamage;
            this.hit = hit;
        }

        public ServerPlayer getPlayer() {
            return (ServerPlayer) getEntity();
        }

        public ThrownEnderpearl getPearlEntity() {
            return pearl;
        }

        public HitResult getHitResult() {
            return hit;
        }

        public float getAttackDamage() {
            return attackDamage;
        }

        public void setAttackDamage(float amount) {
            attackDamage = amount;
        }
    }

    public static class ChorusFruit extends EntityTeleportEvent {
        public ChorusFruit(LivingEntity entity, double x, double y, double z) {
            super(entity, x, y, z);
        }

        public LivingEntity getEntityLiving() {
            return (LivingEntity) getEntity();
        }
    }
}
