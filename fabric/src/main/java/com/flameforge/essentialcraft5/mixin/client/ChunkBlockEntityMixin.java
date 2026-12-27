package com.flameforge.essentialcraft5.mixin.client;

import com.flameforge.essentialcraft5.shim.core.model.BlockEntityUpdates;
import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.llamalad7.mixinextras.injector.wrapoperation.WrapOperation;
import net.minecraft.core.HolderLookup;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.chunk.LevelChunk;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;

@Mixin(LevelChunk.class)
abstract class ChunkBlockEntityMixin {
    // 原版 replaceWithPacketData 的回调没有单独的 Mojmap 名。
    @WrapOperation(method = "method_31716(Lnet/minecraft/core/BlockPos;Lnet/minecraft/world/level/block/entity/BlockEntityType;Lnet/minecraft/nbt/CompoundTag;)V",
            at = @At(value = "INVOKE", target = "Lnet/minecraft/world/level/block/entity/BlockEntity;loadWithComponents(Lnet/minecraft/nbt/CompoundTag;Lnet/minecraft/core/HolderLookup$Provider;)V"),
            require = 1)
    private void ec5$applyChunkTag(BlockEntity entity, CompoundTag tag, HolderLookup.Provider registries, Operation<Void> original) {
        if (entity instanceof BlockEntityUpdates receiver) {
            receiver.ec5$handleUpdateTag(tag, registries);
        } else {
            original.call(entity, tag, registries);
        }
    }
}
