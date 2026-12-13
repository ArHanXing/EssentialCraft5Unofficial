package com.flameforge.essentialcraft5.shim.core.world;

import net.minecraft.world.entity.item.ItemEntity;

public interface ItemLifetime {
    int ec5$lifespan();

    void ec5$lifespan(int value);

    static int get(ItemEntity entity) {
        return ((ItemLifetime) entity).ec5$lifespan();
    }

    static void extend(ItemEntity entity, int duration) {
        long end = (long) entity.getAge() + duration;
        if (end > get(entity)) {
            ((ItemLifetime) entity).ec5$lifespan((int) Math.min(Integer.MAX_VALUE, end));
        }
    }
}
