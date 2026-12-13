package com.flameforge.essentialcraft5.network;

import com.flameforge.essentialcraft5.client.ClientPacketHandler;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.FriendlyByteBuf;
import net.neoforged.neoforge.network.handling.IPayloadContext;

public record S2CPlayerDataPacket(CompoundTag data) {

    public static void encode(S2CPlayerDataPacket packet, FriendlyByteBuf buf) {
        buf.writeNbt(packet.data);
    }

    public static S2CPlayerDataPacket decode(FriendlyByteBuf buf) {
        CompoundTag tag = buf.readNbt();
        return new S2CPlayerDataPacket(tag == null ? new CompoundTag() : tag);
    }

    public static void handle(S2CPlayerDataPacket packet, IPayloadContext ctx) {
        // 只在客户端调（只登记了往客户端的方向），客户端类到这里才加载
        ClientPacketHandler.handlePlayerData(packet.data);
    }
}
