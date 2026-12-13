package com.flameforge.essentialcraft5.network;

import com.flameforge.essentialcraft5.client.boss.BossFxClient;
import net.minecraft.network.FriendlyByteBuf;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.Entity;
import net.minecraftforge.api.distmarker.Dist;
import net.minecraftforge.common.util.FakePlayer;
import net.minecraftforge.fml.DistExecutor;
import net.minecraftforge.network.NetworkEvent;

import java.util.function.Supplier;

// 按事件发（换相、开始、结束），不逐刻发；只发给这只首领的参战者，画面只罩在打它的人身上。
// 类型只追加、不改已有的编号，改了要升 ECNetwork.PROTOCOL；收到时实体可能还没同步到，客户端按 id 找、找不到就忽略。
// INTRO、BANNER、SHAKE 不挂在首领实体上（打倒那一刻实体已经在死），客户端用 BossFxClient.registerUnbound 登记。
// 整屏效果的护眼规矩由客户端守：状态切换 ≥ 10 秒淡入淡出、亮度突变 ≤ 0.1 次 / 秒、常驻叠层只画边缘且 ≤ 0.20。
public record S2CBossFxPacket(int type, int entityId, float a, float b) {

    public static final int PARADOX = 0;
    public static final int BLACKOUT = 1;
    public static final int SKY_DIM = 2;
    public static final int COLLAPSE = 3;
    public static final int INTRO = 4;
    public static final int BANNER = 5;
    public static final int SHAKE = 6;

    public S2CBossFxPacket {
        type = type & 0xFF;
        a = Float.isFinite(a) ? a : 0F;
        b = Float.isFinite(b) ? b : 0F;
    }

    public static S2CBossFxPacket of(int type, Entity boss, float a, float b) {
        return new S2CBossFxPacket(type, boss.getId(), a, b);
    }

    public static void encode(S2CBossFxPacket packet, FriendlyByteBuf buf) {
        buf.writeByte(packet.type);
        buf.writeVarInt(packet.entityId);
        buf.writeFloat(packet.a);
        buf.writeFloat(packet.b);
    }

    public static S2CBossFxPacket decode(FriendlyByteBuf buf) {
        return new S2CBossFxPacket(buf.readUnsignedByte(), buf.readVarInt(), buf.readFloat(), buf.readFloat());
    }

    public static void handle(S2CBossFxPacket packet, Supplier<NetworkEvent.Context> ctx) {
        DistExecutor.unsafeRunWhenOn(Dist.CLIENT, () -> () -> BossFxClient.handle(packet));
    }

    public static void send(Iterable<? extends ServerPlayer> participants, S2CBossFxPacket packet) {
        for (ServerPlayer player : participants) {
            send(player, packet);
        }
    }

    public static void send(ServerPlayer player, S2CBossFxPacket packet) {
        if (!(player instanceof FakePlayer)) {
            ECNetwork.sendTo(player, packet);
        }
    }
}
