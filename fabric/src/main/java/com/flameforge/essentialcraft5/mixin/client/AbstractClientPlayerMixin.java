package com.flameforge.essentialcraft5.mixin.client;

import com.flameforge.essentialcraft5.shim.client.event.ComputeFovModifierEvent;
import com.flameforge.essentialcraft5.shim.core.ShimLoading;
import com.llamalad7.mixinextras.injector.ModifyReturnValue;
import net.minecraft.client.player.AbstractClientPlayer;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;

@Mixin(AbstractClientPlayer.class)
public abstract class AbstractClientPlayerMixin {
    @ModifyReturnValue(method = "getFieldOfViewModifier", at = @At("TAIL"), require = 1)
    private float ec5$fovModifier(float original) {
        ComputeFovModifierEvent event = new ComputeFovModifierEvent((AbstractClientPlayer) (Object) this, original);
        ShimLoading.GAME_BUS.post(event);
        return event.getNewFovModifier();
    }
}
