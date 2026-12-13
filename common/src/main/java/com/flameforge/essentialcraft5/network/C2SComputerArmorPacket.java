package com.flameforge.essentialcraft5.network;

import net.minecraft.network.FriendlyByteBuf;

// 戴没戴头盔、是不是全套、冷却、扣不扣得起 MRU 都由服务端自己查，不信客户端：
// 原作夜视和冲刺都只在客户端算，改过的客户端能无冷却连冲。
public record C2SComputerArmorPacket(byte action) {

    public static final byte NIGHT_VISION = 0;
    public static final byte DASH = 1;

    public static void encode(C2SComputerArmorPacket packet, FriendlyByteBuf buf) {
        buf.writeByte(packet.action);
    }

    public static C2SComputerArmorPacket decode(FriendlyByteBuf buf) {
        return new C2SComputerArmorPacket(buf.readByte());
    }
}
