package com.flameforge.essentialcraft5.mixin.world;

import com.flameforge.essentialcraft5.shim.common.extensions.IForgeMobEffect;
import net.minecraft.world.effect.MobEffect;
import net.minecraft.world.item.ItemStack;
import org.spongepowered.asm.mixin.Mixin;

import java.util.List;

@Mixin(MobEffect.class)
abstract class MobEffectCureMixin implements IForgeMobEffect {
    @Override
    public List<ItemStack> getCurativeItems() {
        return IForgeMobEffect.super.getCurativeItems();
    }
}
