package com.flameforge.essentialcraft5.shim.common.util;

import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.level.portal.PortalInfo;

import java.util.function.Function;

public interface ITeleporter {
    PortalInfo getPortalInfo(Entity entity, ServerLevel destination, Function<ServerLevel, PortalInfo> fallback);

    Entity placeEntity(Entity entity, ServerLevel source, ServerLevel destination, float yaw,
                       Function<Boolean, Entity> reposition);

    boolean isVanilla();

    boolean playTeleportSound(ServerPlayer player, ServerLevel source, ServerLevel destination);
}
