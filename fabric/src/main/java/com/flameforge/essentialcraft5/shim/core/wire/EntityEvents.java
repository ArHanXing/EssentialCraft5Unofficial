package com.flameforge.essentialcraft5.shim.core.wire;

import com.flameforge.essentialcraft5.shim.common.extensions.EntityDataAccess;
import com.flameforge.essentialcraft5.shim.core.ShimLoading;
import com.flameforge.essentialcraft5.shim.event.entity.EntityAttributeCreationEvent;
import com.flameforge.essentialcraft5.shim.event.entity.EntityLeaveLevelEvent;
import com.flameforge.essentialcraft5.shim.event.entity.RegisterSpawnPlacementsEvent;
import com.flameforge.essentialcraft5.shim.event.entity.living.LivingConversionEvent;
import com.flameforge.essentialcraft5.shim.event.entity.living.LivingEquipmentChangeEvent;
import net.fabricmc.fabric.api.entity.event.v1.ServerLivingEntityEvents;
import net.fabricmc.fabric.api.event.lifecycle.v1.ServerEntityEvents;
import net.minecraft.world.entity.Entity;

public final class EntityEvents {
    private EntityEvents() {
    }

    public static void membership(Entity entity, boolean loaded) {
        EntityDataAccess state = (EntityDataAccess) entity;
        if (state.ec5$added() == loaded) {
            return;
        }
        state.ec5$setAdded(loaded);
        if (loaded) {
            entity.onAddedToLevel();
        } else {
            entity.onRemovedFromLevel();
            ShimLoading.GAME_BUS.post(new EntityLeaveLevelEvent(entity, entity.level()));
        }
    }

    public static void register() {
        ServerEntityEvents.EQUIPMENT_CHANGE.register((entity, slot, from, to) ->
                ShimLoading.GAME_BUS.post(new LivingEquipmentChangeEvent(entity, slot, from, to)));
        ServerLivingEntityEvents.MOB_CONVERSION.register((before, after, keepEquipment) ->
                ShimLoading.GAME_BUS.post(new LivingConversionEvent.Post(before, after)));
    }

    public static void registerTypes() {
        ShimLoading.MOD_BUS.post(new EntityAttributeCreationEvent());
        ShimLoading.MOD_BUS.post(new RegisterSpawnPlacementsEvent());
    }
}
