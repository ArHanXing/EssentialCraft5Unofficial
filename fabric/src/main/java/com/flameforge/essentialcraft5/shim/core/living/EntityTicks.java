package com.flameforge.essentialcraft5.shim.core.living;

import com.flameforge.essentialcraft5.shim.event.tick.EntityTickEvent;
import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import net.minecraft.world.entity.Entity;

import static com.flameforge.essentialcraft5.shim.core.ShimLoading.GAME_BUS;

public final class EntityTicks {
    private EntityTicks() {
    }

    public static void tick(Entity entity, Operation<Void> original) {
        if (!GAME_BUS.post(new EntityTickEvent.Pre(entity)).isCanceled()) {
            original.call(entity);
            GAME_BUS.post(new EntityTickEvent.Post(entity));
        }
    }
}
