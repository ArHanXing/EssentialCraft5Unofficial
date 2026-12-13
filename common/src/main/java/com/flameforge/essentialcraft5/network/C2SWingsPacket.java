package com.flameforge.essentialcraft5.network;

import net.minecraft.network.FriendlyByteBuf;
import net.minecraft.server.level.ServerPlayer;
import net.neoforged.neoforge.network.handling.IPayloadContext;

// 原作发的是「坐标 + 玩家 UUID」字符串，服务端直接 setPosition，伪造就能传送任何人。
// 这里只带一个布尔：认人用 ctx.player()，移动由客户端本地加速度，服务端只记开着并按 tick 扣 MRU。
public record C2SWingsPacket(boolean active) {

    public static void encode(C2SWingsPacket packet, FriendlyByteBuf buf) {
        buf.writeBoolean(packet.active);
    }

    public static C2SWingsPacket decode(FriendlyByteBuf buf) {
        return new C2SWingsPacket(buf.readBoolean());
    }

    public static void handle(C2SWingsPacket packet, IPayloadContext ctx) {
        if (ctx.player() instanceof ServerPlayer sender) {
            WingsFlight.handleToggle(sender, packet.active);
        }
    }
}
