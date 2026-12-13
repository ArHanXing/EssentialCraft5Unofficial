package com.flameforge.essentialcraft5.gametest;

import com.flameforge.essentialcraft5.item.WindGearEvents;
import net.minecraft.server.level.ServerPlayer;
import net.neoforged.neoforge.common.CommonHooks;

// 照原版 handleMovePlayer 里和起跳、摔落距离有关的几步收移动包，GameTest 和混合端自检共用；起跳只发 LivingJumpEvent，不加统计、不扣饱食度。
// 服务端按重力模拟的那一步不在这里，要模拟就在两刻之间直接 setOnGround(true)。
public final class WindMovePackets {

    private WindMovePackets() {
    }

    public static void packet(ServerPlayer player, double x, double y, double z, boolean onGround) {
        double dy = y - player.getY();
        if (player.onGround() && !onGround && dy > 0D) {
            CommonHooks.onLivingJump(player);
        }
        if (onGround) {
            player.resetFallDistance();
        } else if (dy < 0D) {
            player.fallDistance -= (float) dy;
        }
        player.setPos(x, y, z);
        player.setOnGround(onGround);
        if (dy > 0D) {
            player.resetFallDistance();
        }
    }

    public static void packet(ServerPlayer player, double y, boolean onGround) {
        packet(player, player.getX(), y, player.getZ(), onGround);
    }

    public static void tick(ServerPlayer player) {
        WindGearEvents.serverTickStart(player);
        WindGearEvents.serverTick(player);
    }
}
