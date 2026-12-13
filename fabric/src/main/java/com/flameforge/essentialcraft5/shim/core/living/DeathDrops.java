package com.flameforge.essentialcraft5.shim.core.living;

import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.item.ItemEntity;

public interface DeathDrops {
    boolean ec5$captureDrop(ItemEntity drop);

    static boolean capture(Object owner, Entity drop) {
        return owner instanceof DeathDrops capture && drop instanceof ItemEntity item && capture.ec5$captureDrop(item);
    }
}
