package com.flameforge.essentialcraft5.util;

import net.minecraft.network.protocol.Packet;
import net.minecraft.network.protocol.game.ClientboundAddEntityPacket;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.LightningBolt;
import net.minecraft.world.level.ChunkPos;
import net.minecraft.world.phys.Vec3;
import org.jetbrains.annotations.Nullable;

// 服务端不建实体，只把生成实体包发给看得到的玩家：光 setVisualOnly(true) 再 addFreshEntity 不够，
// 原版 LightningBolt.tick 不查 visualOnly，铜块和避雷针照样受影响。要伤害由调用方自己对目标造成，或拿返回的闪电调 thunderHit。
public final class ECLightning {

    private ECLightning() {
    }

    // 返回的闪电不在世界里，只当参数用（例如 player.thunderHit(level, bolt)）
    @Nullable
    public static LightningBolt visual(ServerLevel level, Vec3 pos) {
        LightningBolt bolt = EntityType.LIGHTNING_BOLT.create(level);
        if (bolt == null) {
            return null;
        }
        bolt.moveTo(pos.x, pos.y, pos.z);
        bolt.setVisualOnly(true);
        // 不进世界就没有 ServerEntity，getAddEntityPacket 用不了，直接按闪电自己的位置拼包
        Packet<?> packet = new ClientboundAddEntityPacket(bolt.getId(), bolt.getUUID(), bolt.getX(), bolt.getY(), bolt.getZ(),
                bolt.getXRot(), bolt.getYRot(), bolt.getType(), 0, Vec3.ZERO, bolt.getYHeadRot());
        for (ServerPlayer viewer : level.getChunkSource().chunkMap.getPlayers(new ChunkPos(bolt.blockPosition()), false)) {
            viewer.connection.send(packet);
        }
        return bolt;
    }
}
