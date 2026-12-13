package com.flameforge.essentialcraft5.client.matrix;

import com.flameforge.essentialcraft5.api.IPlayerData;
import com.flameforge.essentialcraft5.network.S2CMatrixCodexPacket;
import com.flameforge.essentialcraft5.network.S2CMatrixStatusPacket;
import com.flameforge.essentialcraft5.player.PlayerDataEvents;
import net.minecraft.client.Minecraft;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.world.entity.player.Player;

public final class MatrixClient {

    private static CompoundTag lastStatus = new CompoundTag();

    private MatrixClient() {
    }

    public static void handleCodex(S2CMatrixCodexPacket packet) {
        Player player = Minecraft.getInstance().player;
        IPlayerData data = player == null ? null : PlayerDataEvents.get(player);
        if (data == null) {
            return;
        }
        if (packet.replace()) {
            data.clearMatrixCodex();
        }
        packet.codex().forEach(data::addMatrixCodex);
        packet.codexHoanna().forEach(data::addMatrixCodexHoanna);
    }

    public static void handleStatus(S2CMatrixStatusPacket packet) {
        lastStatus = packet.status();
    }

    public static CompoundTag lastStatus() {
        return lastStatus;
    }
}
