package com.flameforge.essentialcraft5.client;

import com.flameforge.essentialcraft5.EssentialCraft5;
import com.flameforge.essentialcraft5.api.IPlayerData;
import com.flameforge.essentialcraft5.config.ECConfig;
import com.flameforge.essentialcraft5.player.PlayerDataEvents;
import net.minecraft.client.Minecraft;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.world.entity.player.Player;
import net.neoforged.fml.config.ConfigTracker;
import net.neoforged.fml.config.ModConfig;

public final class ClientPacketHandler {

    private ClientPacketHandler() {
    }

    public static void handlePlayerData(CompoundTag tag) {
        Player player = Minecraft.getInstance().player;
        if (player == null) {
            return;
        }
        IPlayerData data = PlayerDataEvents.get(player);
        if (data != null) {
            // 普通同步包不带图谱，收包时保留本地那份
            data.deserializeSync(tag);
            data.clearDirty();
        }
    }

    // 照进服握手的做法载入（ConfigTracker.acceptSyncedConfig）再发 Reloading 事件，研究手册、物品提示这些读配置的地方才会跟着更新。
    // 集成服、局域网房主跳过：和集成服共用同一个规格对象，本来就是新的。
    public static void handleConfigResync(String fileName, byte[] data) {
        Minecraft minecraft = Minecraft.getInstance();
        if (minecraft.isLocalServer()) {
            return;
        }
        ModConfig config = ECConfig.serverConfig();
        // 只认本模组的 SERVER 配置：不能借这个包改别的模组的配置
        if (config == null || !config.getFileName().equals(fileName)) {
            return;
        }
        try {
            ConfigTracker.acceptSyncedConfig(config, data);
        } catch (RuntimeException e) {
            EssentialCraft5.LOGGER.warn("[配置] 载入服务器重发的配置失败：{}", e.toString());
        }
    }
}
