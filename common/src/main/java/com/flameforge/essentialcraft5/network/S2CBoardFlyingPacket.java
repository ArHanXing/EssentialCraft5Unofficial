package com.flameforge.essentialcraft5.network;

import net.minecraft.network.FriendlyByteBuf;
import net.minecraft.server.level.ServerPlayer;
import net.minecraftforge.common.util.FakePlayer;
import net.minecraftforge.network.PacketDistributor;

// 原版不把别人的 abilities.flying 发给旁人，客户端按落没落地估，起跳、爬梯子、缓降时都会误判。
// 只在状态变化时发给追踪者，有人开始追踪时再补发一次；本人不发，客户端自己看能力。
public record S2CBoardFlyingPacket(int entityId, boolean flying) {

    public static void encode(S2CBoardFlyingPacket packet, FriendlyByteBuf buf) {
        buf.writeVarInt(packet.entityId);
        buf.writeBoolean(packet.flying);
    }

    public static S2CBoardFlyingPacket decode(FriendlyByteBuf buf) {
        return new S2CBoardFlyingPacket(buf.readVarInt(), buf.readBoolean());
    }

    public static void sendToTrackers(ServerPlayer player, boolean flying) {
        ECNetwork.CHANNEL.send(PacketDistributor.TRACKING_ENTITY.with(() -> player), new S2CBoardFlyingPacket(player.getId(), flying));
    }

    public static void sendTo(ServerPlayer tracker, ServerPlayer target, boolean flying) {
        if (!(tracker instanceof FakePlayer)) {
            ECNetwork.sendTo(tracker, new S2CBoardFlyingPacket(target.getId(), flying));
        }
    }
}
