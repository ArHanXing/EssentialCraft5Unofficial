package com.flameforge.essentialcraft5.network;

import net.minecraft.network.FriendlyByteBuf;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.util.Mth;
import net.minecraftforge.network.PacketDistributor;

// 发之前已经在服务端限过频（gun/GunMatrixFx），不是每发都发；客户端找不到这个实体就什么都不做
public record S2CGunMatrixHitPacket(int entity, int intensity) {

    public static final int MIN_INTENSITY = 1;
    public static final int MAX_INTENSITY = 3;

    public static void encode(S2CGunMatrixHitPacket packet, FriendlyByteBuf buf) {
        buf.writeVarInt(packet.entity);
        buf.writeByte(Mth.clamp(packet.intensity, MIN_INTENSITY, MAX_INTENSITY));
    }

    public static S2CGunMatrixHitPacket decode(FriendlyByteBuf buf) {
        int entity = buf.readVarInt();
        return new S2CGunMatrixHitPacket(entity, Mth.clamp(buf.readByte(), MIN_INTENSITY, MAX_INTENSITY));
    }

    public static void sendAround(ServerPlayer target, int intensity) {
        ECNetwork.CHANNEL.send(PacketDistributor.TRACKING_ENTITY_AND_SELF.with(() -> target), new S2CGunMatrixHitPacket(target.getId(), intensity));
    }
}
