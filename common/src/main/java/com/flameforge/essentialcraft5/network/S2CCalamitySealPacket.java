package com.flameforge.essentialcraft5.network;

import net.minecraft.network.FriendlyByteBuf;
import net.minecraft.server.level.ServerPlayer;
import net.neoforged.neoforge.common.util.FakePlayer;

// 封着时每秒重发一次，客户端 3 秒收不到就当解开；不挂在首领实体上，实体不在客户端追踪范围里时「解开」也要送得到。
// 封印全解了也在打时只有 ENGAGED 这一位，客户端照样显示四个已解的图标。
public record S2CCalamitySealPacket(int state) {

    public static final int ENGAGED = 16;

    public S2CCalamitySealPacket {
        state = state & 0x1F;
    }

    public static void encode(S2CCalamitySealPacket packet, FriendlyByteBuf buf) {
        buf.writeByte(packet.state);
    }

    public static S2CCalamitySealPacket decode(FriendlyByteBuf buf) {
        return new S2CCalamitySealPacket(buf.readUnsignedByte());
    }

    public int mask() {
        return state & 15;
    }

    public boolean engaged() {
        return (state & ENGAGED) != 0;
    }

    public static void send(ServerPlayer player, int state) {
        if (!(player instanceof FakePlayer)) {
            ECNetwork.sendTo(player, new S2CCalamitySealPacket(state));
        }
    }
}
