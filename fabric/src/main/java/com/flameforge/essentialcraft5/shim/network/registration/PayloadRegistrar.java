package com.flameforge.essentialcraft5.shim.network.registration;

import com.flameforge.essentialcraft5.shim.network.ProtocolCheck;
import com.flameforge.essentialcraft5.shim.network.handling.IPayloadContext;
import net.fabricmc.fabric.api.networking.v1.PayloadTypeRegistry;
import net.fabricmc.fabric.api.networking.v1.ServerPlayNetworking;
import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;

import java.util.ArrayList;
import java.util.List;
import java.util.Objects;
import java.util.function.BiConsumer;

public final class PayloadRegistrar {
    private static final List<Clientbound<?>> CLIENTBOUND = new ArrayList<>();
    private static String protocol;

    public PayloadRegistrar(String version) {
        if (protocol != null) {
            throw new IllegalStateException("重复登记网络通道");
        }
        protocol = Objects.requireNonNull(version);
        ProtocolCheck.registerServer(version, version::equals);
    }

    public <T extends CustomPacketPayload> void playToServer(CustomPacketPayload.Type<T> type,
            StreamCodec<? super RegistryFriendlyByteBuf, T> codec, BiConsumer<T, IPayloadContext> handler) {
        PayloadTypeRegistry.playC2S().register(type, codec);
        if (!ServerPlayNetworking.registerGlobalReceiver(type, (packet, context) -> {
            var sender = context.player();
            handler.accept(packet, new IPayloadContext.Received(sender, sender.connection.connection));
        })) {
            throw new IllegalStateException("重复登记服务端消息 " + type.id());
        }
    }

    public <T extends CustomPacketPayload> void playToClient(CustomPacketPayload.Type<T> type,
            StreamCodec<? super RegistryFriendlyByteBuf, T> codec, BiConsumer<T, IPayloadContext> handler) {
        PayloadTypeRegistry.playS2C().register(type, codec);
        CLIENTBOUND.add(new Clientbound<>(type, handler));
    }

    public static String version() {
        return Objects.requireNonNull(protocol, "网络协议尚未登记");
    }

    public static List<Clientbound<?>> clientbound() {
        return List.copyOf(CLIENTBOUND);
    }

    public record Clientbound<T extends CustomPacketPayload>(CustomPacketPayload.Type<T> type,
                                                             BiConsumer<T, IPayloadContext> handler) {
    }
}
