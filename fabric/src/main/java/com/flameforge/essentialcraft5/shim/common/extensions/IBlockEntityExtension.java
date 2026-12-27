package com.flameforge.essentialcraft5.shim.common.extensions;

import com.flameforge.essentialcraft5.shim.capabilities.CapabilityLifetime;
import com.flameforge.essentialcraft5.shim.client.model.data.ModelData;
import net.minecraft.core.HolderLookup;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.Connection;
import net.minecraft.network.protocol.game.ClientboundBlockEntityDataPacket;
import net.minecraft.world.level.block.entity.BlockEntity;

public interface IBlockEntityExtension {
    default ModelData getModelData() {
        return ModelData.EMPTY;
    }

    default void ec5$onLoad() {
        ec5$invalidateCapabilities();
    }

    default void onChunkUnloaded() {
        ec5$invalidateCapabilities();
    }

    default void ec5$invalidateCapabilities() {
        CapabilityLifetime.invalidate((BlockEntity) this);
    }

    default void ec5$handleUpdateTag(CompoundTag tag, HolderLookup.Provider provider) {
        ((BlockEntity) this).loadWithComponents(tag, provider);
    }

    default void ec5$onDataPacket(Connection connection, ClientboundBlockEntityDataPacket packet, HolderLookup.Provider provider) {
        if (!packet.getTag().isEmpty()) {
            ((BlockEntity) this).loadWithComponents(packet.getTag(), provider);
        }
    }
}
