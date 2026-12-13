package com.flameforge.essentialcraft5.compat.curio;

import java.util.UUID;

import net.fabricmc.api.EnvType;
import net.fabricmc.fabric.api.client.networking.v1.ClientPlayNetworking;
import net.fabricmc.fabric.api.entity.FakePlayer;
import net.fabricmc.fabric.api.networking.v1.PacketByteBufs;
import net.fabricmc.fabric.api.networking.v1.PlayerLookup;
import net.fabricmc.fabric.api.networking.v1.ServerPlayNetworking;
import net.fabricmc.loader.api.FabricLoader;
import net.minecraft.network.FriendlyByteBuf;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerPlayer;

// 实体生成包可能还在队列里，饰品栏遮罩先按 UUID 记住，不等客户端能按实体 id 找到玩家。
public record CurioSealSignal(UUID wearer, boolean sealed) {
    private static final ResourceLocation ID = new ResourceLocation("essentialcraft5", "trinket_seal");

    public static void register() {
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
            FriendlyByteBuf buffer = PacketByteBufs.create();
            buffer.writeUUID(wearer);
            buffer.writeBoolean(sealed);
            ServerPlayNetworking.send(receiver, ID, buffer);
        }
    }

    private static final class Client {
        private static void register() {
            ClientPlayNetworking.registerGlobalReceiver(ID, (client, listener, buffer, response) -> {
                UUID id = buffer.readUUID();
                boolean enabled = buffer.readBoolean();
                client.execute(() -> {
                    if (client.getConnection() == listener && listener.isAcceptingMessages()) {
                        CurioSealClientState.mark(id, enabled);
                    }
                });
            });
        }
    }
}
