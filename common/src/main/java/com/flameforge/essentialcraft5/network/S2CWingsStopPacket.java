package com.flameforge.essentialcraft5.network;

import net.minecraft.network.FriendlyByteBuf;
import net.neoforged.neoforge.network.handling.IPayloadContext;

public record S2CWingsStopPacket() {

    public static void encode(S2CWingsStopPacket packet, FriendlyByteBuf buf) {
    }

    public static S2CWingsStopPacket decode(FriendlyByteBuf buf) {
        return new S2CWingsStopPacket();
    }

    /** 只改 {@link WingsFlight} 的静态字段，不碰客户端类 */
    public static void handle(S2CWingsStopPacket packet, IPayloadContext ctx) {
        WingsFlight.onStopReceived();
    }
}
