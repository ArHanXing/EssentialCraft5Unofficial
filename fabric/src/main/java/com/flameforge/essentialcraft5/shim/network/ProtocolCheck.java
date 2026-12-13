package com.flameforge.essentialcraft5.shim.network;

import net.fabricmc.fabric.api.networking.v1.PacketByteBufs;
import net.fabricmc.fabric.api.networking.v1.ServerLoginConnectionEvents;
import net.fabricmc.fabric.api.networking.v1.ServerLoginNetworking;
import net.minecraft.network.FriendlyByteBuf;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceLocation;

import java.util.function.Predicate;

public final class ProtocolCheck {
    static final ResourceLocation QUERY = ResourceLocation.fromNamespaceAndPath("essentialcraft5", "protocol");
    private static final int MAX_LENGTH = 32;

    private ProtocolCheck() {
    }

    static boolean accepts(boolean understood, FriendlyByteBuf reply, Predicate<String> supported) {
        if (!understood || reply == null) {
            return false;
        }
        String remote;
        try {
            remote = reply.readUtf(MAX_LENGTH);
        } catch (RuntimeException invalid) {
            return false;
        }
        return !reply.isReadable() && supported.test(remote);
    }

    static FriendlyByteBuf reply(String version) {
        return PacketByteBufs.create().writeUtf(version, MAX_LENGTH);
    }

    public static void registerServer(String version, Predicate<String> supported) {
        if (!ServerLoginNetworking.registerGlobalReceiver(QUERY, (server, listener, understood, data, sync, sender) -> {
            if (!accepts(understood, data, supported)) {
                listener.disconnect(Component.literal("EssentialCraft 5 requires a matching Fabric client (protocol "
                        + version + "). 请安装与服务端匹配的源质魔法 5 Fabric 版。"));
            }
        })) {
            throw new IllegalStateException("重复登记网络协议检查");
        }
        ServerLoginConnectionEvents.QUERY_START.register((listener, server, sender, sync) ->
                sender.sendPacket(QUERY, PacketByteBufs.empty()));
    }
}
