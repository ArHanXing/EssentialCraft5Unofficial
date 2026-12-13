package com.flameforge.essentialcraft5.network;

import com.flameforge.essentialcraft5.client.BuilderClientStatus;
import net.minecraft.network.FriendlyByteBuf;

// 随身容器的内容客户端不一定有，储存物品、矩阵容量也是服务端的数，所以准星下提示的料数和可用 MRU 用这里的
public record S2CBuilderStatusPacket(int state, long have, long haveInContainers, long mru, int done, int total, int queueAhead,
                                     int pauseTicksLeft, int undoReady) {

    public static final int IDLE = 0;
    public static final int RUNNING = 1;
    public static final int PAUSED = 2;
    public static final int QUEUED = 3;
    public static final int UNDOING = 4;
    // 暂停原因由服务端给，客户端不按手头的料反推：看得见却取不出来的料也算在手头里
    public static final int PAUSED_MRU = 5;
    // 这时 done 是已连上的格数，total 是上限
    public static final int SURVEYING = 6;

    public static boolean paused(int state) {
        return state == PAUSED || state == PAUSED_MRU;
    }

    public static void encode(S2CBuilderStatusPacket packet, FriendlyByteBuf buf) {
        buf.writeByte(packet.state);
        buf.writeVarLong(packet.have);
        buf.writeVarLong(packet.haveInContainers);
        buf.writeVarLong(packet.mru + 1);
        buf.writeVarInt(packet.done);
        buf.writeVarInt(packet.total);
        buf.writeVarInt(packet.queueAhead);
        buf.writeVarInt(packet.pauseTicksLeft);
        buf.writeByte(packet.undoReady);
    }

    public static S2CBuilderStatusPacket decode(FriendlyByteBuf buf) {
        return new S2CBuilderStatusPacket(buf.readUnsignedByte(), buf.readVarLong(), buf.readVarLong(), buf.readVarLong() - 1,
                buf.readVarInt(), buf.readVarInt(), buf.readVarInt(), buf.readVarInt(), buf.readUnsignedByte());
    }

    public static void handleClient(S2CBuilderStatusPacket packet) {
        BuilderClientStatus.accept(packet);
    }
}
