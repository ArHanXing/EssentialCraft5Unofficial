package com.flameforge.essentialcraft5.network;

import net.minecraft.network.FriendlyByteBuf;
import net.minecraft.server.level.ServerPlayer;
import net.minecraftforge.network.NetworkEvent;

import java.util.function.Supplier;

// 原作发「坐标 + 玩家 UUID」，服务端直接 setPosition，伪造就能传送任何人。这里不带坐标和 UUID，认人用 ctx.getSender()；
// 移动由客户端本地加速（玩家移动本来就是客户端说了算），服务端只记开着、按 tick 扣 MRU。
public record C2SWingsPacket(boolean active) {

    public static void encode(C2SWingsPacket packet, FriendlyByteBuf buf) {
        buf.writeBoolean(packet.active);
    }

    public static C2SWingsPacket decode(FriendlyByteBuf buf) {
        return new C2SWingsPacket(buf.readBoolean());
    }

    public static void handle(C2SWingsPacket packet, Supplier<NetworkEvent.Context> ctx) {
        ServerPlayer sender = ctx.get().getSender();
        if (sender != null) {
            WingsFlight.handleToggle(sender, packet.active);
        }
    }
}
