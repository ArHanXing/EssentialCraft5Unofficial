package com.flameforge.essentialcraft5.compat.curio;

import java.util.UUID;

import net.fabricmc.api.EnvType;
import net.fabricmc.fabric.api.client.networking.v1.ClientPlayNetworking;
import net.fabricmc.fabric.api.entity.FakePlayer;
import net.fabricmc.fabric.api.networking.v1.PayloadTypeRegistry;
import net.fabricmc.fabric.api.networking.v1.PlayerLookup;
import net.fabricmc.fabric.api.networking.v1.ServerPlayNetworking;
import net.fabricmc.loader.api.FabricLoader;
import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerPlayer;

// 实体生成包可能还在队列里，饰品栏遮罩先按 UUID 记住，不等客户端能按实体 id 找到玩家。
public record CurioSealSignal(UUID wearer, boolean sealed) implements CustomPacketPayload {
    private static final Type<CurioSealSignal> TYPE = new Type<>(ResourceLocation.fromNamespaceAndPath("essentialcraft5", "trinket_seal"));
    private static final StreamCodec<RegistryFriendlyByteBuf, CurioSealSignal> CODEC = StreamCodec.of((buffer, packet) -> {
        buffer.writeUUID(packet.wearer());
        buffer.writeBoolean(packet.sealed());
    }, buffer -> new CurioSealSignal(buffer.readUUID(), buffer.readBoolean()));

    @Override
    public Type<CurioSealSignal> type() {
        return TYPE;
    }

    public static void register() {
        PayloadTypeRegistry.playS2C().register(TYPE, CODEC);
        if (FabricLoader.getInstance().getEnvironmentType() == EnvType.CLIENT) {
            Client.register();
        }
    }

    static void broadcast(ServerPlayer player, boolean sealed) {
        CurioSealSignal signal = new CurioSealSignal(player.getUUID(), sealed);
        signal.send(player);
        PlayerLookup.tracking(player).forEach(signal::send);
    }

    void send(ServerPlayer receiver) {
        if (!(receiver instanceof FakePlayer)) {
            ServerPlayNetworking.send(receiver, this);
        }
    }

    private static final class Client {
        private static void register() {
            ClientPlayNetworking.registerGlobalReceiver(TYPE, (packet, context) ->
                    CurioSealClientState.mark(packet.wearer(), packet.sealed()));
        }
    }
}
