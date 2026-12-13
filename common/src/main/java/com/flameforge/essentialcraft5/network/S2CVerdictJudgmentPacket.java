package com.flameforge.essentialcraft5.network;

import com.flameforge.essentialcraft5.client.vfx.weapon.VerdictClient;
import net.minecraft.network.FriendlyByteBuf;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.LivingEntity;
import net.minecraftforge.network.PacketDistributor;
import org.jetbrains.annotations.Nullable;

import java.util.List;
import java.util.function.Consumer;

// 蓄力的画面客户端看施放者在不在用刀自己画，不发包；只在至少打实一下时发一次
public record S2CVerdictJudgmentPacket(int caster, float radius, int[] targets) {

    // 同断罪的 max_targets 上限
    public static final int MAX_TARGETS = 64;

    // 测试玩家不在玩家列表里，收不到真包
    @Nullable
    public static volatile Consumer<S2CVerdictJudgmentPacket> testSink;

    public static void sendAround(ServerPlayer caster, double radius, List<LivingEntity> landed) {
        int n = Math.min(MAX_TARGETS, landed.size());
        int[] ids = new int[n];
        for (int i = 0; i < n; i++) {
            ids[i] = landed.get(i).getId();
        }
        S2CVerdictJudgmentPacket packet = new S2CVerdictJudgmentPacket(caster.getId(), (float) radius, ids);
        Consumer<S2CVerdictJudgmentPacket> sink = testSink;
        if (sink != null) {
            sink.accept(packet);
        }
        ECNetwork.CHANNEL.send(PacketDistributor.TRACKING_ENTITY_AND_SELF.with(() -> caster), packet);
    }

    public static void encode(S2CVerdictJudgmentPacket p, FriendlyByteBuf buf) {
        buf.writeVarInt(p.caster);
        buf.writeFloat(p.radius);
        buf.writeVarInt(p.targets.length);
        for (int id : p.targets) {
            buf.writeVarInt(id);
        }
    }

    public static S2CVerdictJudgmentPacket decode(FriendlyByteBuf buf) {
        int caster = buf.readVarInt();
        float radius = buf.readFloat();
        int n = Math.min(MAX_TARGETS, Math.max(0, buf.readVarInt()));
        int[] ids = new int[n];
        for (int i = 0; i < n; i++) {
            ids[i] = buf.readVarInt();
        }
        return new S2CVerdictJudgmentPacket(caster, Float.isFinite(radius) ? Math.max(0F, Math.min(radius, 64F)) : 6F, ids);
    }

    public static void handleClient(S2CVerdictJudgmentPacket packet) {
        VerdictClient.onJudgment(packet);
    }
}
