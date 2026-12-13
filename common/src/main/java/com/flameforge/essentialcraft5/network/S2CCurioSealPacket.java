package com.flameforge.essentialcraft5.network;

import net.minecraft.network.FriendlyByteBuf;
import net.minecraft.server.level.ServerPlayer;
import net.minecraftforge.common.util.FakePlayer;
import net.minecraftforge.network.PacketDistributor;

import java.util.ArrayList;
import java.util.List;

// 旁人收到的包来源名留空，名字只给本人做提示；有人开始追踪一名被压制的玩家时要单独补发一次。
public record S2CCurioSealPacket(int entityId, boolean sealed, List<String> sources, int moreSources) {

    public static final int MAX_NAMES = 3;
    /** 原版玩家名上限 */
    private static final int NAME_MAX = 16;

    public S2CCurioSealPacket {
        sources = List.copyOf(sources.size() > MAX_NAMES ? sources.subList(0, MAX_NAMES) : sources);
        moreSources = Math.max(0, moreSources);
    }

    public static void encode(S2CCurioSealPacket packet, FriendlyByteBuf buf) {
        buf.writeVarInt(packet.entityId);
        buf.writeBoolean(packet.sealed);
        buf.writeVarInt(packet.sources.size());
        for (String name : packet.sources) {
            buf.writeUtf(name.length() > NAME_MAX ? name.substring(0, NAME_MAX) : name, NAME_MAX);
        }
        buf.writeVarInt(packet.moreSources);
    }

    public static S2CCurioSealPacket decode(FriendlyByteBuf buf) {
        int entityId = buf.readVarInt();
        boolean sealed = buf.readBoolean();
        int count = buf.readVarInt();
        if (count < 0 || count > MAX_NAMES) {
            throw new IllegalArgumentException("Too many seal source names: " + count);
        }
        List<String> names = new ArrayList<>(count);
        for (int i = 0; i < count; i++) {
            names.add(buf.readUtf(NAME_MAX));
        }
        return new S2CCurioSealPacket(entityId, sealed, names, buf.readVarInt());
    }

    public static void sendState(ServerPlayer player, boolean sealed, List<String> names, int more) {
        if (!(player instanceof FakePlayer)) {
            ECNetwork.sendTo(player, new S2CCurioSealPacket(player.getId(), sealed, names, more));
        }
        ECNetwork.CHANNEL.send(PacketDistributor.TRACKING_ENTITY.with(() -> player),
                new S2CCurioSealPacket(player.getId(), sealed, List.of(), 0));
    }

    public static void sendNames(ServerPlayer player, List<String> names, int more) {
        if (!(player instanceof FakePlayer)) {
            ECNetwork.sendTo(player, new S2CCurioSealPacket(player.getId(), true, names, more));
        }
    }

    public static void sendTo(ServerPlayer tracker, ServerPlayer target) {
        if (!(tracker instanceof FakePlayer)) {
            ECNetwork.sendTo(tracker, new S2CCurioSealPacket(target.getId(), true, List.of(), 0));
        }
    }
}
