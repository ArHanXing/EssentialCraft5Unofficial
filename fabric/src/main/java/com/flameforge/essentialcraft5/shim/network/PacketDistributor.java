package com.flameforge.essentialcraft5.shim.network;

import com.flameforge.essentialcraft5.shim.server.ServerLifecycleHooks;
import net.fabricmc.fabric.api.networking.v1.PlayerLookup;
import net.minecraft.network.protocol.Packet;
import net.minecraft.resources.ResourceKey;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.chunk.LevelChunk;
import net.minecraft.world.phys.Vec3;

import java.util.Collection;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.function.Function;
import java.util.function.Supplier;

public final class PacketDistributor<T> {
    public static final PacketDistributor<ServerPlayer> PLAYER = new PacketDistributor<>(List::of);
    public static final PacketDistributor<Entity> TRACKING_ENTITY = new PacketDistributor<>(PlayerLookup::tracking);
    public static final PacketDistributor<Entity> TRACKING_ENTITY_AND_SELF = new PacketDistributor<>(entity -> {
        var players = new LinkedHashSet<>(PlayerLookup.tracking(entity));
        if (entity instanceof ServerPlayer owner) {
            players.add(owner);
        }
        return players;
    });
    public static final PacketDistributor<LevelChunk> TRACKING_CHUNK = new PacketDistributor<>(chunk ->
            PlayerLookup.tracking((ServerLevel) chunk.getLevel(), chunk.getPos()));
    public static final PacketDistributor<TargetPoint> NEAR = new PacketDistributor<>(point -> {
        var server = ServerLifecycleHooks.getCurrentServer();
        ServerLevel level = server == null ? null : server.getLevel(point.dimension());
        return level == null ? List.of() : PlayerLookup.around(level, new Vec3(point.x(), point.y(), point.z()), point.radius());
    });

    private final Function<T, Collection<ServerPlayer>> lookup;

    private PacketDistributor(Function<T, Collection<ServerPlayer>> lookup) {
        this.lookup = lookup;
    }

    public PacketTarget with(Supplier<T> target) {
        return new PacketTarget(lookup.apply(target.get()));
    }

    public record TargetPoint(double x, double y, double z, double radius, ResourceKey<Level> dimension) {
        public static Supplier<TargetPoint> p(double x, double y, double z, double radius, ResourceKey<Level> dimension) {
            return () -> new TargetPoint(x, y, z, radius, dimension);
        }
    }

    public record PacketTarget(Collection<ServerPlayer> players) {
        public void send(Packet<?> packet) {
            for (ServerPlayer player : players) {
                player.connection.send(packet);
            }
        }
    }
}
