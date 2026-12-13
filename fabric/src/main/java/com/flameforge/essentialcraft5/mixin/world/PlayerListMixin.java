package com.flameforge.essentialcraft5.mixin.world;

import com.flameforge.essentialcraft5.shim.core.ShimLoading;
import com.flameforge.essentialcraft5.shim.event.entity.player.PlayerEvent;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.Connection;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.server.players.PlayerList;
import net.minecraft.world.level.storage.LevelResource;
import org.spongepowered.asm.mixin.Final;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

@Mixin(PlayerList.class)
abstract class PlayerListMixin {
    @Shadow @Final private MinecraftServer server;

    // 要在 loadGameTypes 清掉存档里的飞行状态之前通知。
    @Inject(method = "load", at = @At("RETURN"), require = 1)
    private void essentialcraft5$loaded(ServerPlayer player, CallbackInfoReturnable<CompoundTag> cir) {
        if (cir.getReturnValue() != null) {
            ShimLoading.GAME_BUS.post(new PlayerEvent.LoadFromFile(player,
                    server.getWorldPath(LevelResource.PLAYER_DATA_DIR).toFile(), player.getStringUUID()));
        }
    }

    @Inject(method = "placeNewPlayer", at = @At("TAIL"), require = 1)
    private void essentialcraft5$joined(Connection connection, ServerPlayer player, CallbackInfo ci) {
        ShimLoading.GAME_BUS.post(new PlayerEvent.PlayerLoggedInEvent(player));
    }
}
