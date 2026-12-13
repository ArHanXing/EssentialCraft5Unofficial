package com.flameforge.essentialcraft5.network;

import com.flameforge.essentialcraft5.client.BuilderClientStatus;
import io.netty.handler.codec.DecoderException;
import net.minecraft.network.FriendlyByteBuf;
import net.minecraft.resources.ResourceLocation;

import java.util.ArrayList;
import java.util.List;

// 随身容器里的东西客户端看不到，撤销栈只在服务端，所以这些数由服务端给，限频后回。
// clearedSince：那条记录之后做过清除类，清除的结果不能撤，也不越过它撤更早那次放置。
public record S2CBuilderPanelPacket(int undoState, int undoShape, int undoWidth, int undoLength, int undoHeight, int undoCells, int undoAgeSeconds,
                                    boolean clearedSince, List<Entry> materials, boolean truncated, boolean containersSeen,
                                    List<ResourceLocation> recent) {

    public static final int MAX_MATERIALS = 64;
    public static final int MAX_RECENT = 16;

    public static final int UNDO_READY = 0;
    public static final int UNDO_NONE = 1;
    public static final int UNDO_CLEARED = 2;
    public static final int UNDO_EXPIRED = 3;
    public static final int UNDO_FAR = 4;
    public static final int UNDO_BUSY = 5;
    public static final int UNDO_OFF = 6;

    public record Entry(ResourceLocation item, long body, long box) {
        public long total() {
            return body + box;
        }
    }

    public static void encode(S2CBuilderPanelPacket packet, FriendlyByteBuf buf) {
        buf.writeByte(packet.undoState);
        buf.writeByte(packet.undoShape < 0 ? 255 : packet.undoShape);
        buf.writeVarInt(packet.undoWidth);
        buf.writeVarInt(packet.undoLength);
        buf.writeVarInt(packet.undoHeight);
        buf.writeVarInt(packet.undoCells);
        buf.writeVarInt(packet.undoAgeSeconds);
        buf.writeBoolean(packet.clearedSince);
        int n = Math.min(packet.materials.size(), MAX_MATERIALS);
        buf.writeVarInt(n);
        for (int i = 0; i < n; i++) {
            Entry entry = packet.materials.get(i);
            buf.writeResourceLocation(entry.item);
            buf.writeVarLong(entry.body);
            buf.writeVarLong(entry.box);
        }
        buf.writeBoolean(packet.truncated);
        buf.writeBoolean(packet.containersSeen);
        int m = Math.min(packet.recent.size(), MAX_RECENT);
        buf.writeVarInt(m);
        for (int i = 0; i < m; i++) {
            buf.writeResourceLocation(packet.recent.get(i));
        }
    }

    public static S2CBuilderPanelPacket decode(FriendlyByteBuf buf) {
        int state = buf.readUnsignedByte();
        int shape = buf.readUnsignedByte();
        int w = buf.readVarInt();
        int l = buf.readVarInt();
        int h = buf.readVarInt();
        int cells = buf.readVarInt();
        int age = buf.readVarInt();
        boolean cleared = buf.readBoolean();
        int n = buf.readVarInt();
        if (n < 0 || n > MAX_MATERIALS) {
            throw new DecoderException("创世神之杖面板清单的材料种数不对：" + n);
        }
        List<Entry> materials = new ArrayList<>(n);
        for (int i = 0; i < n; i++) {
            materials.add(new Entry(buf.readResourceLocation(), buf.readVarLong(), buf.readVarLong()));
        }
        boolean truncated = buf.readBoolean();
        boolean seen = buf.readBoolean();
        int m = buf.readVarInt();
        if (m < 0 || m > MAX_RECENT) {
            throw new DecoderException("创世神之杖面板清单的最近拆下种数不对：" + m);
        }
        List<ResourceLocation> recent = new ArrayList<>(m);
        for (int i = 0; i < m; i++) {
            recent.add(buf.readResourceLocation());
        }
        return new S2CBuilderPanelPacket(state, shape == 255 ? -1 : shape, w, l, h, cells, age, cleared, List.copyOf(materials), truncated, seen,
                List.copyOf(recent));
    }

    public static void handleClient(S2CBuilderPanelPacket packet) {
        BuilderClientStatus.acceptPanel(packet);
    }
}
