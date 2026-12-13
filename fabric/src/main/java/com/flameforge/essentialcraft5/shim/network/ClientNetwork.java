package com.flameforge.essentialcraft5.shim.network;

import com.flameforge.essentialcraft5.shim.network.handling.IPayloadContext;
import com.flameforge.essentialcraft5.shim.network.registration.PayloadRegistrar;
import net.fabricmc.fabric.api.client.networking.v1.ClientLoginNetworking;
import net.fabricmc.fabric.api.client.networking.v1.ClientPlayNetworking;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;

import java.util.concurrent.CompletableFuture;

public final class ClientNetwork {
    private ClientNetwork() {
    }

    public static void register() {
        String version = PayloadRegistrar.version();
        if (!ClientLoginNetworking.registerGlobalReceiver(ProtocolCheck.QUERY, (client, listener, data, callbacks) ->
                CompletableFuture.completedFuture(ProtocolCheck.reply(version)))) {
            throw new IllegalStateException("重复登记客户端协议检查");
        }
        PayloadRegistrar.clientbound().forEach(ClientNetwork::install);
    }

    private static <T extends CustomPacketPayload> void install(PayloadRegistrar.Clientbound<T> entry) {
        if (!ClientPlayNetworking.registerGlobalReceiver(entry.type(), (packet, context) -> {
            var player = context.player();
            entry.handler().accept(packet, new IPayloadContext.Received(player, player.connection.getConnection()));
        })) {
            throw new IllegalStateException("重复登记客户端消息 " + entry.type().id());
        }
    }

    static void send(CustomPacketPayload packet) {
        ClientPlayNetworking.send(packet);
    }
}
