package com.flameforge.essentialcraft5.shim.core.wire;

import com.flameforge.essentialcraft5.shim.core.trinkets.migration.TrinketMigration;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.server.level.ServerPlayer;
import net.fabricmc.fabric.api.entity.event.v1.ServerPlayerEvents;

public final class PlayerPersistence {
    private PlayerPersistence() {
    }

    public static void register() {
        ServerPlayerEvents.COPY_FROM.register((original, player, alive) -> copy(original, player));
    }

    private static void copy(ServerPlayer original, ServerPlayer player) {
        String name = ServerPlayer.PERSISTED_NBT_TAG;
        CompoundTag data = original.getPersistentData();
        if (data.contains(name, CompoundTag.TAG_COMPOUND)) {
            player.getPersistentData().put(name, data.getCompound(name).copy());
        }
        TrinketMigration.copy(original, player);
    }
}
