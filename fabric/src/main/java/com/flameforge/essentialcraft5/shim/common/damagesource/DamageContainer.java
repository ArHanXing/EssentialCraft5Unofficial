package com.flameforge.essentialcraft5.shim.common.damagesource;

import com.flameforge.essentialcraft5.shim.event.entity.living.LivingShieldBlockEvent;
import net.minecraft.world.damagesource.DamageSource;

public class DamageContainer {
    public enum Reduction {
        INVULNERABILITY, ARMOR, ENCHANTMENTS, MOB_EFFECTS, ABSORPTION, INNATE_RESISTANCE
    }

    private static final int REDUCTION_COUNT = Reduction.values().length;

    private final DamageSource source;
    private final float original;
    private final float[] reductions = new float[REDUCTION_COUNT];
    private float damage;
    private float blocked;
    private float shieldDamage;

    public DamageContainer(DamageSource source, float originalDamage) {
        this.source = source;
        original = originalDamage;
        damage = originalDamage;
    }

    public DamageSource getSource() {
        return source;
    }

    public float getOriginalDamage() {
        return original;
    }

    public float getNewDamage() {
        return damage;
    }

    public void setNewDamage(float damage) {
        this.damage = damage;
    }

    public float getReduction(Reduction type) {
        return reductions[type.ordinal()];
    }

    public void setReduction(Reduction type, float amount) {
        reductions[type.ordinal()] = amount;
        damage -= amount;
    }

    public float getBlockedDamage() {
        return blocked;
    }

    public float getShieldDamage() {
        return shieldDamage;
    }

    public void setBlockedDamage(LivingShieldBlockEvent event) {
        if (event.getBlocked()) {
            blocked = event.getBlockedDamage();
            shieldDamage = event.shieldDamage();
            damage -= blocked;
        }
    }
}
