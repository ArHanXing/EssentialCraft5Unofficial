package com.flameforge.essentialcraft5.mixin.world;

import com.flameforge.essentialcraft5.shim.common.extensions.IMobEffectExtension;
import net.minecraft.world.effect.MobEffect;
import org.spongepowered.asm.mixin.Mixin;

@Mixin(MobEffect.class)
abstract class MobEffectCureMixin implements IMobEffectExtension {
}
