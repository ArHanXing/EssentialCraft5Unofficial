package com.flameforge.essentialcraft5.teleport;

import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.level.portal.PortalInfo;
import net.minecraftforge.common.util.ITeleporter;

import java.util.Objects;
import java.util.function.Function;

// getPortalInfo 永不返回 null：那时玩家已经从原世界移除，返回 null 会卡在没有世界的状态。
// placeEntity 走原版的 apply(false)，进末地不生成黑曜石平台；不放传送门音效，传送器自己在出发点、到达点各放一次。
public record FixedTeleporter(PortalInfo info) implements ITeleporter {

    public FixedTeleporter {
        Objects.requireNonNull(info, "落点必须在换维度之前算好");
    }

    @Override
    public PortalInfo getPortalInfo(Entity entity, ServerLevel destWorld, Function<ServerLevel, PortalInfo> defaultPortalInfo) {
        return info;
    }

    @Override
    public Entity placeEntity(Entity entity, ServerLevel currentWorld, ServerLevel destWorld, float yaw, Function<Boolean, Entity> repositionEntity) {
        return repositionEntity.apply(false);
    }

    @Override
    public boolean isVanilla() {
        return false;
    }

    @Override
    public boolean playTeleportSound(ServerPlayer player, ServerLevel sourceWorld, ServerLevel destWorld) {
        return false;
    }
}
