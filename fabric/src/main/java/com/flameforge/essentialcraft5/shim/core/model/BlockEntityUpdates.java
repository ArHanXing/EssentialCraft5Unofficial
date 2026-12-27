package com.flameforge.essentialcraft5.shim.core.model;

import net.minecraft.core.HolderLookup;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.Connection;
import net.minecraft.network.protocol.game.ClientboundBlockEntityDataPacket;

// 区块附带的精简标签和单独的更新包并不一定使用同一种读法。
public interface BlockEntityUpdates {
    void ec5$handleUpdateTag(CompoundTag tag, HolderLookup.Provider registries);

    interface WithPacket extends BlockEntityUpdates {
        void ec5$onDataPacket(Connection connection, ClientboundBlockEntityDataPacket packet, HolderLookup.Provider registries);
    }
}
