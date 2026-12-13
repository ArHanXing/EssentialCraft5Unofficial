package com.flameforge.essentialcraft5.shim.event.entity;

import com.flameforge.essentialcraft5.shim.eventbus.api.Event;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.Mob;
import net.minecraft.world.entity.SpawnPlacements;
import net.minecraft.world.level.levelgen.Heightmap;

public class SpawnPlacementRegisterEvent extends Event {
    public enum Operation {
        REPLACE
    }

    // 只登记本模组新建的实体，每种实体只有一条规则。
    public <T extends Mob> void register(EntityType<T> type, SpawnPlacements.Type placement, Heightmap.Types heightmap,
                                         SpawnPlacements.SpawnPredicate<T> predicate, Operation operation) {
        SpawnPlacements.register(type, placement, heightmap, predicate);
    }
}
