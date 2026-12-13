package com.flameforge.essentialcraft5.mixin.seal;

import com.flameforge.essentialcraft5.entity.boss.seal.CalamitySeal;
import com.llamalad7.mixinextras.injector.ModifyReturnValue;
import net.minecraft.world.item.ItemStack;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;

@Mixin(ItemStack.class)
abstract class ItemStackFoilSealMixin {
    @ModifyReturnValue(method = "hasFoil()Z", at = @At("RETURN"), require = 1)
    private boolean ec5$sealFoil(boolean foil) {
        ItemStack stack = (ItemStack) (Object) this;
        return foil && (CalamitySeal.noOne() || !stack.isEnchanted() || !CalamitySeal.isSealedStack(stack));
    }
}
