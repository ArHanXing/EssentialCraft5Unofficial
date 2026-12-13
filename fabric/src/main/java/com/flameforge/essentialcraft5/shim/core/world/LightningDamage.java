package com.flameforge.essentialcraft5.shim.core.world;

import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.LightningBolt;

public final class LightningDamage {
    private record Hit(LightningBolt bolt, float damage) {
    }

    private static final ThreadLocal<Hit> HIT = new ThreadLocal<>();

    private LightningDamage() {
    }

    public static float amount(LightningBolt bolt, float fallback) {
        Hit hit = HIT.get();
        return hit != null && hit.bolt() == bolt ? hit.damage() : fallback;
    }

    public static void strike(Entity target, ServerLevel level, LightningBolt bolt, float damage) {
        Hit parent = HIT.get();
        HIT.set(new Hit(bolt, damage));
        try {
            target.thunderHit(level, bolt);
        } finally {
            if (parent == null) {
                HIT.remove();
            } else {
                HIT.set(parent);
            }
        }
    }
}
