package com.flameforge.essentialcraft5.network;

import net.minecraft.network.FriendlyByteBuf;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.item.ItemStack;
import net.minecraftforge.network.PacketDistributor;

import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;

// 压制期间 Curios 比对的是遮罩视图，真物品摘下、换掉它都看不见，不发自己的单格包，旁人客户端那份饰品栏会一直是旧的。
// 所以由 SealSlotKeeper 每刻对账，发现某格真物品变了就补发；客户端只用 Curios 公开接口写那一格。
public record S2CCurioSealSlotPacket(int entityId, String curioId, int slot, ItemStack stack) {

    // Curios 的槽位名都很短，限长防恶意包
    private static final int ID_MAX = 64;

    private static final Map<UUID, List<S2CCurioSealSlotPacket>> CAPTURE = new ConcurrentHashMap<>();

    public static void encode(S2CCurioSealSlotPacket packet, FriendlyByteBuf buf) {
        buf.writeVarInt(packet.entityId);
        buf.writeUtf(packet.curioId, ID_MAX);
        buf.writeVarInt(packet.slot);
        buf.writeItem(packet.stack);
    }

    public static S2CCurioSealSlotPacket decode(FriendlyByteBuf buf) {
        int entityId = buf.readVarInt();
        String curioId = buf.readUtf(ID_MAX);
        int slot = buf.readVarInt();
        return new S2CCurioSealSlotPacket(entityId, curioId, slot, buf.readItem());
    }

    public static void send(ServerPlayer player, String curioId, int slot, ItemStack stack) {
        S2CCurioSealSlotPacket packet = new S2CCurioSealSlotPacket(player.getId(), curioId, slot, stack.copy());
        List<S2CCurioSealSlotPacket> capture = CAPTURE.get(player.getUUID());
        if (capture != null) {
            capture.add(packet);
        }
        ECNetwork.CHANNEL.send(PacketDistributor.TRACKING_ENTITY_AND_SELF.with(() -> player), packet);
    }

    public static List<S2CCurioSealSlotPacket> captureForTest(UUID player) {
        List<S2CCurioSealSlotPacket> list = Collections.synchronizedList(new ArrayList<>());
        CAPTURE.put(player, list);
        return list;
    }

    public static void stopCapture(UUID player) {
        CAPTURE.remove(player);
    }
}
