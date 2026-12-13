package com.flameforge.essentialcraft5.network;

import net.minecraft.network.FriendlyByteBuf;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.util.Mth;
import net.minecraft.world.phys.Vec3;
import net.minecraftforge.network.PacketDistributor;

// 原作每发生成一个会存盘的射线实体，这里不生成实体，只发这个包；射手自己的客户端从枪口画，不从镜头位置画。
// 起点用 double，远离原点也不丢精度；终点存相对起点的 float 偏移，射线最长 64 格够用。
public record S2CGunBeamPacket(int shooter, Vec3 from, Vec3 to, int balance) {

    // 射程也是 64，射线另一端的人照样在范围里
    public static final double SEND_RANGE = 64D;
    public static final int MAX_BALANCE = 4;

    public static void encode(S2CGunBeamPacket packet, FriendlyByteBuf buf) {
        buf.writeInt(packet.shooter);
        buf.writeDouble(packet.from.x);
        buf.writeDouble(packet.from.y);
        buf.writeDouble(packet.from.z);
        buf.writeFloat((float) (packet.to.x - packet.from.x));
        buf.writeFloat((float) (packet.to.y - packet.from.y));
        buf.writeFloat((float) (packet.to.z - packet.from.z));
        buf.writeByte(Mth.clamp(packet.balance, 0, MAX_BALANCE));
    }

    public static S2CGunBeamPacket decode(FriendlyByteBuf buf) {
        int shooter = buf.readInt();
        Vec3 from = new Vec3(buf.readDouble(), buf.readDouble(), buf.readDouble());
        float dx = buf.readFloat();
        float dy = buf.readFloat();
        float dz = buf.readFloat();
        int balance = Mth.clamp(buf.readByte(), 0, MAX_BALANCE);
        if (!Float.isFinite(dx) || !Float.isFinite(dy) || !Float.isFinite(dz)) {
            return new S2CGunBeamPacket(shooter, from, from, balance);
        }
        return new S2CGunBeamPacket(shooter, from, from.add(dx, dy, dz), balance);
    }

    public static void sendAround(ServerLevel level, int shooter, Vec3 from, Vec3 to, int balance) {
        ECNetwork.CHANNEL.send(PacketDistributor.NEAR.with(PacketDistributor.TargetPoint.p(from.x, from.y, from.z, SEND_RANGE, level.dimension())),
                new S2CGunBeamPacket(shooter, from, to, balance));
    }
}
