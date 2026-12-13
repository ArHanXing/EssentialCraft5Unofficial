package com.flameforge.essentialcraft5.network;

import com.flameforge.essentialcraft5.client.GearFxClient;
import net.minecraft.network.FriendlyByteBuf;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.phys.Vec3;
import org.jetbrains.annotations.Nullable;

import java.util.function.Consumer;

// 只管画面，结算全在服务端，客户端收不到也不影响。
// 画法在各自的客户端类里用 GearFxClient.register 登记，换画法服务端不用动。
public record S2CGearFxPacket(int type, int entity, double x, double y, double z, float param) {

    public static final double RANGE = 64D;

    @Nullable
    private static volatile Consumer<S2CGearFxPacket> testSink;

    public static void setTestSink(@Nullable Consumer<S2CGearFxPacket> sink) {
        testSink = sink;
    }

    @Nullable
    public GearFx kind() {
        return GearFx.byId(type);
    }

    public Vec3 pos() {
        return new Vec3(x, y, z);
    }

    public static void sendAround(ServerLevel level, GearFx type, @Nullable Entity entity, Vec3 pos, float param) {
        S2CGearFxPacket packet = new S2CGearFxPacket(type.ordinal(), entity == null ? -1 : entity.getId(), pos.x, pos.y, pos.z, param);
        Consumer<S2CGearFxPacket> sink = testSink;
        if (sink != null) {
            sink.accept(packet);
        }
        double r2 = RANGE * RANGE;
        for (ServerPlayer player : level.players()) {
            if (player.distanceToSqr(pos) <= r2) {
                ECNetwork.sendTo(player, packet);
            }
        }
    }

    public static void encode(S2CGearFxPacket p, FriendlyByteBuf buf) {
        buf.writeByte(p.type);
        buf.writeVarInt(Math.max(0, p.entity + 1));
        buf.writeDouble(p.x);
        buf.writeDouble(p.y);
        buf.writeDouble(p.z);
        buf.writeFloat(p.param);
    }

    public static S2CGearFxPacket decode(FriendlyByteBuf buf) {
        int type = buf.readUnsignedByte();
        int entity = buf.readVarInt() - 1;
        double x = finite(buf.readDouble());
        double y = finite(buf.readDouble());
        double z = finite(buf.readDouble());
        float param = buf.readFloat();
        return new S2CGearFxPacket(type, entity, x, y, z, Float.isFinite(param) ? param : 0F);
    }

    private static double finite(double v) {
        return Double.isFinite(v) ? v : 0D;
    }

    public static void handleClient(S2CGearFxPacket packet) {
        GearFxClient.handle(packet);
    }
}
