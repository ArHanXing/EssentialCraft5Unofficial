package com.flameforge.essentialcraft5.shim.network;

import com.flameforge.essentialcraft5.shim.server.ServerLifecycleHooks;
import net.fabricmc.fabric.api.networking.v1.PlayerLookup;
import net.fabricmc.fabric.api.networking.v1.ServerPlayNetworking;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.level.ChunkPos;
import net.minecraft.world.phys.Vec3;

import java.util.Collection;
import java.util.LinkedHashSet;

public final class PacketDistributor {
    private PacketDistributor() {
    }

    public static void sendToPlayer(ServerPlayer player, CustomPacketPayload packet) {
        ServerPlayNetworking.send(player, packet);
    }

    public static void sendToServer(CustomPacketPayload packet) {
        ClientNetwork.send(packet);
    }

    public static void sendToPlayersNear(ServerLevel level, ServerPlayer except, double x, double y, double z,
                                         double radius, CustomPacketPayload packet) {
        for (ServerPlayer player : PlayerLookup.around(level, new Vec3(x, y, z), radius)) {
            if (player != except) {
                sendToPlayer(player, packet);
            }
        }
    }

    public static void sendToPlayersTrackingEntity(Entity entity, CustomPacketPayload packet) {
        send(PlayerLookup.tracking(entity), packet);
    }

    public static void sendToPlayersTrackingEntityAndSelf(Entity entity, CustomPacketPayload packet) {
        var players = new LinkedHashSet<>(PlayerLookup.tracking(entity));
        if (entity instanceof ServerPlayer owner) {
            players.add(owner);
        }
        send(players, packet);
    }

    public static void sendToPlayersTrackingChunk(ServerLevel level, ChunkPos chunk, CustomPacketPayload packet) {
        send(PlayerLookup.tracking(level, chunk), packet);
    }

    public static void sendToAllPlayers(CustomPacketPayload packet) {
        var server = ServerLifecycleHooks.getCurrentServer();
        if (server != null) {
            send(PlayerLookup.all(server), packet);
        }
    }

    private static void send(Collection<ServerPlayer> players, CustomPacketPayload packet) {
        for (ServerPlayer player : players) {
            sendToPlayer(player, packet);
        }
    }
}
