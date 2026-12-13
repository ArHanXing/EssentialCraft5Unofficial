package com.flameforge.essentialcraft5.mixin.client;

import com.flameforge.essentialcraft5.shim.client.event.ClientPlayerNetworkEvent;
import com.flameforge.essentialcraft5.shim.client.event.RecipesUpdatedEvent;
import com.flameforge.essentialcraft5.shim.core.ShimLoading;
import net.minecraft.client.multiplayer.ClientPacketListener;
import net.minecraft.network.protocol.game.ClientboundRespawnPacket;
import net.minecraft.network.protocol.game.ClientboundUpdateRecipesPacket;
import net.minecraft.world.item.crafting.RecipeManager;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@Mixin(ClientPacketListener.class)
public abstract class ClientPacketListenerMixin {
    @Shadow public abstract RecipeManager getRecipeManager();

    @Inject(method = "handleUpdateRecipes", at = @At("TAIL"), require = 1)
    private void ec5$recipes(ClientboundUpdateRecipesPacket packet, CallbackInfo ci) {
        ShimLoading.GAME_BUS.post(new RecipesUpdatedEvent(getRecipeManager()));
    }

    @Inject(method = "handleRespawn", at = @At("TAIL"), require = 1)
    private void ec5$clone(ClientboundRespawnPacket packet, CallbackInfo ci) {
        ShimLoading.GAME_BUS.post(new ClientPlayerNetworkEvent.Clone());
    }
}
