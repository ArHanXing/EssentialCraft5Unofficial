package com.flameforge.essentialcraft5.shim.common.world;

import net.minecraft.world.entity.EntityType;
import net.minecraft.world.level.biome.MobSpawnSettings;

import java.util.HashMap;
import java.util.Map;

public final class MobSpawnSettingsBuilder {
    private final MobSpawnSettings original;
    private final Map<EntityType<?>, MobSpawnSettings.MobSpawnCost> costs = new HashMap<>();

    public MobSpawnSettingsBuilder(MobSpawnSettings original) {
        this.original = original;
    }

    public void addMobCharge(EntityType<?> type, double charge, double budget) {
        costs.put(type, new MobSpawnSettings.MobSpawnCost(budget, charge));
    }

    public MobSpawnSettings.MobSpawnCost getCost(EntityType<?> type) {
        return costs.containsKey(type) ? costs.get(type) : original.getMobSpawnCost(type);
    }
}
