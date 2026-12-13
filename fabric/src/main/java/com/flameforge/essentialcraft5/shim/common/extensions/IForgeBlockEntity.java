package com.flameforge.essentialcraft5.shim.common.extensions;

import com.flameforge.essentialcraft5.shim.client.model.data.ModelData;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.Connection;
import net.minecraft.network.protocol.game.ClientboundBlockEntityDataPacket;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.phys.AABB;

public interface IForgeBlockEntity {
    default void onLoad() {
        ((BlockEntity) this).reviveCaps();
    }

    default void onChunkUnloaded() {
        ((BlockEntity) this).invalidateCaps();
    }

    default ModelData getModelData() {
        return ModelData.EMPTY;
    }

    default AABB getRenderBoundingBox() {
        return new AABB(((BlockEntity) this).getBlockPos());
    }

    default void handleUpdateTag(CompoundTag tag) {
        ((BlockEntity) this).load(tag);
    }

    default void onDataPacket(Connection connection, ClientboundBlockEntityDataPacket packet) {
        CompoundTag tag = packet.getTag();
        if (tag != null) {
            ((BlockEntity) this).load(tag);
        }
    }
}
