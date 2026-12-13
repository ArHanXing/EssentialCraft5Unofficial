package com.flameforge.essentialcraft5.network;

import net.minecraft.network.FriendlyByteBuf;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.util.Mth;
import net.neoforged.neoforge.common.util.FakePlayer;

// 强震由服务端决定：每 20 tick 以 15% 概率、没戴 μ 指环时推一把并发这个包，平均约 6.7 秒一次。
// FULL 对应 roll +1.0°、pitch +0.6°，客户端再乘淡入值、「屏幕扭曲效果」和 camera_shake 配置。
public record S2CHoannaJoltPacket(int strength) {

    public static final int FULL = 100;

    public S2CHoannaJoltPacket {
        strength = Mth.clamp(strength, 0, FULL);
    }

    public float scale() {
        return strength / (float) FULL;
    }

    public static void encode(S2CHoannaJoltPacket packet, FriendlyByteBuf buf) {
        buf.writeByte(packet.strength);
    }

    public static S2CHoannaJoltPacket decode(FriendlyByteBuf buf) {
        return new S2CHoannaJoltPacket(buf.readUnsignedByte());
    }

    public static void send(ServerPlayer player, int strength) {
        if (!(player instanceof FakePlayer)) {
            ECNetwork.sendTo(player, new S2CHoannaJoltPacket(strength));
        }
    }
}
