package com.flameforge.essentialcraft5.shim.network;

import com.flameforge.essentialcraft5.shim.network.simple.SimpleChannel;
import net.fabricmc.fabric.api.client.networking.v1.ClientLoginNetworking;
import net.fabricmc.fabric.api.client.networking.v1.ClientPlayNetworking;
import net.minecraft.network.FriendlyByteBuf;

import java.util.concurrent.CompletableFuture;

public final class ClientNetwork {
    private ClientNetwork() {
    }

    public static void register() {
        if (!ClientLoginNetworking.registerGlobalReceiver(ProtocolCheck.QUERY, (client, listener, data, callbacks) ->
                CompletableFuture.completedFuture(ProtocolCheck.reply(NetworkRegistry.version())))) {
            throw new IllegalStateException("重复登记客户端协议检查");
        }
        SimpleChannel channel = NetworkRegistry.channel();
        if (!ClientPlayNetworking.registerGlobalReceiver(channel.id(), (client, listener, buffer, response) -> {
            Runnable task = channel.receive(buffer, NetworkDirection.PLAY_TO_CLIENT, null);
            client.execute(() -> {
                if (client.getConnection() == listener && listener.isAcceptingMessages()) {
                    task.run();
                }
            });
        })) {
            throw new IllegalStateException("重复登记客户端通道 " + channel.id());
        }
    }

    public static void send(SimpleChannel channel, FriendlyByteBuf buffer) {
        ClientPlayNetworking.send(channel.id(), buffer);
    }
}
