package com.flameforge.essentialcraft5.shim.network;

import com.flameforge.essentialcraft5.shim.network.simple.SimpleChannel;
import net.minecraft.resources.ResourceLocation;

import java.util.function.Predicate;
import java.util.function.Supplier;

public final class NetworkRegistry {
    private static SimpleChannel channel;
    private static String version;
    private static Predicate<String> serverAccepts;

    private NetworkRegistry() {
    }

    public static SimpleChannel newSimpleChannel(ResourceLocation id, Supplier<String> protocol,
                                                  Predicate<String> client, Predicate<String> server) {
        if (channel != null) {
            throw new IllegalStateException("重复登记通道 " + id);
        }
        version = protocol.get();
        if (!client.test(version) || !server.test(version)) {
            throw new IllegalArgumentException("本地网络协议不匹配");
        }
        serverAccepts = server;
        channel = new SimpleChannel(id);
        return channel;
    }

    public static void start() {
        channel.registerServer();
        ProtocolCheck.registerServer(version, serverAccepts);
    }

    static SimpleChannel channel() {
        return channel;
    }

    static String version() {
        return version;
    }
}
