package com.flameforge.essentialcraft5.network;

import com.flameforge.essentialcraft5.hoanna.event.HoannaEvent;
import net.minecraft.network.FriendlyByteBuf;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.neoforged.neoforge.common.util.FakePlayer;

// 客户端按收到时的 gameTime 还原起止时间，淡入淡出自己算，所以整个事件期间只在变化时发一次，不用每刻同步。
// 登录、换维度、重生时单发给这个人，不在海纳尔发 none()；客户端离开海纳尔也会自己清零。
public record S2CHoannaEventPacket(HoannaEvent event, int remaining, int total) {

    public S2CHoannaEventPacket {
        total = Math.max(0, total);
        remaining = Math.max(0, Math.min(remaining, total));
        if (event.isNone() || total == 0) {
            event = HoannaEvent.NONE;
            remaining = 0;
            total = 0;
        }
    }

    public static S2CHoannaEventPacket none() {
        return new S2CHoannaEventPacket(HoannaEvent.NONE, 0, 0);
    }

    public static void encode(S2CHoannaEventPacket packet, FriendlyByteBuf buf) {
        buf.writeByte(packet.event.id());
        buf.writeInt(packet.remaining);
        buf.writeInt(packet.total);
    }

    public static S2CHoannaEventPacket decode(FriendlyByteBuf buf) {
        HoannaEvent event = HoannaEvent.fromId(buf.readUnsignedByte());
        int remaining = buf.readInt();
        int total = buf.readInt();
        return new S2CHoannaEventPacket(event, remaining, total);
    }

    // 假玩家不发：混合端上发给假玩家的包会一直攒在队列里
    public static void send(ServerPlayer player, S2CHoannaEventPacket packet) {
        if (!(player instanceof FakePlayer)) {
            ECNetwork.sendTo(player, packet);
        }
    }

    public static void broadcast(ServerLevel level, S2CHoannaEventPacket packet) {
        for (ServerPlayer player : level.players()) {
            send(player, packet);
        }
    }
}
