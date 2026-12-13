package com.flameforge.essentialcraft5.shim.event.entity;

import com.flameforge.essentialcraft5.shim.bus.api.Event;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.Mob;
import net.minecraft.world.entity.SpawnPlacementType;
import net.minecraft.world.entity.SpawnPlacements;
import net.minecraft.world.level.levelgen.Heightmap;

public class RegisterSpawnPlacementsEvent extends Event {
    public enum Operation {
        REPLACE
    }

    // 只登记本模组新建的实体，每种实体只有一条规则。
    public <T extends Mob> void register(EntityType<T> type, SpawnPlacementType placement, Heightmap.Types heightmap,
                                         SpawnPlacements.SpawnPredicate<T> predicate, Operation operation) {
        SpawnPlacements.register(type, placement, heightmap, predicate);
    }
}
