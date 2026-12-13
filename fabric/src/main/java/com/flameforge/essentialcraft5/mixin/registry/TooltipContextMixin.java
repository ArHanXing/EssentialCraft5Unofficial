package com.flameforge.essentialcraft5.mixin.registry;

import com.flameforge.essentialcraft5.shim.core.item.TooltipLevels;
import net.minecraft.world.item.Item;
import net.minecraft.world.level.Level;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

@Mixin(Item.TooltipContext.class)
interface TooltipContextMixin {
    @Inject(method = "of(Lnet/minecraft/world/level/Level;)Lnet/minecraft/world/item/Item$TooltipContext;", at = @At("RETURN"), require = 1)
    private static void ec5$remember(Level level, CallbackInfoReturnable<Item.TooltipContext> cir) {
        TooltipLevels.register(cir.getReturnValue(), level);
    }
}
