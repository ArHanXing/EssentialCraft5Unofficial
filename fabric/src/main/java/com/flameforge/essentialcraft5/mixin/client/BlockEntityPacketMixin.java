package com.flameforge.essentialcraft5.mixin.client;

import com.flameforge.essentialcraft5.shim.core.model.BlockEntityUpdates;
import net.minecraft.client.multiplayer.ClientPacketListener;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.protocol.game.ClientboundBlockEntityDataPacket;
import net.minecraft.world.level.block.entity.BlockEntity;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@Mixin(ClientPacketListener.class)
abstract class BlockEntityPacketMixin {
    // 原版 handleBlockEntityData 的回调没有单独的 Mojmap 名。富集仓停机发空标签，要在原版跳过它之前处理。
    @Inject(method = "method_38542(Lnet/minecraft/network/protocol/game/ClientboundBlockEntityDataPacket;Lnet/minecraft/world/level/block/entity/BlockEntity;)V",
            at = @At("HEAD"), cancellable = true, require = 1)
    private void ec5$applyPacket(ClientboundBlockEntityDataPacket packet, BlockEntity entity, CallbackInfo ci) {
        if (!(entity instanceof BlockEntityUpdates receiver)) {
            return;
        }
        ClientPacketListener listener = (ClientPacketListener) (Object) this;
        if (receiver instanceof BlockEntityUpdates.WithPacket handler) {
            handler.onDataPacket(listener.getConnection(), packet);
        } else {
            CompoundTag tag = packet.getTag();
            receiver.handleUpdateTag(tag == null ? new CompoundTag() : tag);
        }
        ci.cancel();
    }
}
