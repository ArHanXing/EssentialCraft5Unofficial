package com.flameforge.essentialcraft5.mixin.registry;

import com.flameforge.essentialcraft5.shim.registries.DeferredHolder;
import net.minecraft.core.Holder;
import net.minecraft.world.effect.MobEffect;
import net.minecraft.world.entity.LivingEntity;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.ModifyVariable;

@Mixin(LivingEntity.class)
abstract class LivingEffectsMixin {
    @ModifyVariable(method = {"hasEffect", "getEffect", "removeEffectNoUpdate"},
            at = @At("HEAD"), argsOnly = true, ordinal = 0, require = 3)
    private Holder<MobEffect> ec5$effectKey(Holder<MobEffect> effect) {
        return DeferredHolder.canonical(effect);
    }
}
