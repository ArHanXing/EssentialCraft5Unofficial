package com.flameforge.essentialcraft5.network;

import com.flameforge.essentialcraft5.api.IPlayerData;
import com.flameforge.essentialcraft5.client.matrix.MatrixClient;
import net.minecraft.network.FriendlyByteBuf;
import net.minecraftforge.api.distmarker.Dist;
import net.minecraftforge.fml.DistExecutor;
import net.minecraftforge.network.NetworkEvent;
import org.jetbrains.annotations.Nullable;

import java.util.ArrayList;
import java.util.List;
import java.util.function.Supplier;

// 普通同步包不带图谱，图谱单独走这个包：登录、重生、换维度发整份，平时新记一种只发那一条。
// 解码限长，超出的包直接报错断开。
public record S2CMatrixCodexPacket(boolean replace, List<String> codex, List<String> codexHoanna) {

    // 配置 codex_max_entries 的上限也不超过它
    public static final int MAX_ENTRIES = 4096;
    public static final int MAX_ID_LENGTH = 256;

    public static S2CMatrixCodexPacket full(IPlayerData data) {
        return new S2CMatrixCodexPacket(true, List.copyOf(data.getMatrixCodex()), List.copyOf(data.getMatrixCodexHoanna()));
    }

    public static S2CMatrixCodexPacket added(@Nullable String codexId, @Nullable String hoannaId) {
        return new S2CMatrixCodexPacket(false, codexId == null ? List.of() : List.of(codexId), hoannaId == null ? List.of() : List.of(hoannaId));
    }

    public static void encode(S2CMatrixCodexPacket packet, FriendlyByteBuf buf) {
        buf.writeBoolean(packet.replace);
        writeList(buf, packet.codex);
        writeList(buf, packet.codexHoanna);
    }

    public static S2CMatrixCodexPacket decode(FriendlyByteBuf buf) {
        boolean replace = buf.readBoolean();
        List<String> codex = readList(buf);
        List<String> hoanna = readList(buf);
        return new S2CMatrixCodexPacket(replace, codex, hoanna);
    }

    public static void handle(S2CMatrixCodexPacket packet, Supplier<NetworkEvent.Context> ctx) {
        // 客户端类只在 lambda 执行时才加载，专用服不会碰到
        DistExecutor.unsafeRunWhenOn(Dist.CLIENT, () -> () -> MatrixClient.handleCodex(packet));
    }

    private static void writeList(FriendlyByteBuf buf, List<String> values) {
        int size = Math.min(values.size(), MAX_ENTRIES);
        buf.writeVarInt(size);
        for (int i = 0; i < size; i++) {
            buf.writeUtf(values.get(i), MAX_ID_LENGTH);
        }
    }

    private static List<String> readList(FriendlyByteBuf buf) {
        int size = buf.readVarInt();
        if (size < 0 || size > MAX_ENTRIES) {
            throw new IllegalArgumentException("矩阵图谱包条目数不对：" + size);
        }
        List<String> values = new ArrayList<>(size);
        for (int i = 0; i < size; i++) {
            values.add(buf.readUtf(MAX_ID_LENGTH));
        }
        return values;
    }
}
