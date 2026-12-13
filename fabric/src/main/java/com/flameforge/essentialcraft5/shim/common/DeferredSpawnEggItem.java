package com.flameforge.essentialcraft5.shim.common;

import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.Mob;
import net.minecraft.world.item.SpawnEggItem;

import java.util.function.Supplier;

public class DeferredSpawnEggItem extends SpawnEggItem {
    public DeferredSpawnEggItem(Supplier<? extends EntityType<? extends Mob>> type, int background, int highlight,
                             Properties properties) {
        super(type.get(), background, highlight, properties);
    }
}
