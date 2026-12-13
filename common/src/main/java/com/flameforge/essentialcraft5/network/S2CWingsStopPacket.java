package com.flameforge.essentialcraft5.network;

import net.minecraft.network.FriendlyByteBuf;
import net.minecraftforge.network.NetworkEvent;

import java.util.function.Supplier;

public record S2CWingsStopPacket() {

    public static void encode(S2CWingsStopPacket packet, FriendlyByteBuf buf) {
    }

    public static S2CWingsStopPacket decode(FriendlyByteBuf buf) {
        return new S2CWingsStopPacket();
    }

    /** 只改 {@link WingsFlight} 的静态字段，不碰客户端类，所以不用 DistExecutor */
    public static void handle(S2CWingsStopPacket packet, Supplier<NetworkEvent.Context> ctx) {
        WingsFlight.onStopReceived();
    }
}
