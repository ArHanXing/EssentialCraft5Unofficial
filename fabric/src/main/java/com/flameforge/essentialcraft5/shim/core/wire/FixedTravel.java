package com.flameforge.essentialcraft5.shim.core.wire;

import com.flameforge.essentialcraft5.shim.common.util.ITeleporter;
import net.fabricmc.fabric.api.dimension.v1.FabricDimensions;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.Entity;

public final class FixedTravel {
    private static final ThreadLocal<ServerPlayer> SILENT = new ThreadLocal<>();

    private FixedTravel() {
    }

    public static boolean silent(ServerPlayer player) {
        return SILENT.get() == player;
    }

    public static Entity change(ServerPlayer player, ServerLevel target, ITeleporter teleporter) {
        if (player.isRemoved()) {
            return null;
        }
        ServerLevel source = player.serverLevel();
        return TravelGate.run(player, target, null, () -> {
            var info = teleporter.getPortalInfo(player, target, ignored -> null);
            if (info == null) {
                return null;
            }
            ServerPlayer old = SILENT.get();
            if (!teleporter.playTeleportSound(player, source, target)) {
                SILENT.set(player);
            } else {
                SILENT.remove();
            }
            try {
                return teleporter.placeEntity(player, source, target, player.getYRot(),
                        createPortal -> FabricDimensions.teleport(player, target, info));
            } finally {
                if (old == null) {
                    SILENT.remove();
                } else {
                    SILENT.set(old);
                }
            }
        });
    }
}
