package com.flameforge.essentialcraft5.shim.common.extensions;

import java.util.Set;

import com.flameforge.essentialcraft5.shim.common.EffectCure;
import com.flameforge.essentialcraft5.shim.common.EffectCures;
import net.minecraft.world.effect.MobEffectInstance;
import net.minecraft.world.effect.MobEffects;

public interface IMobEffectExtension {
    default void fillEffectCures(Set<EffectCure> cures, MobEffectInstance instance) {
        cures.addAll(EffectCures.DEFAULT_CURES);
        if (instance.getEffect().is(MobEffects.POISON)) {
            cures.add(EffectCures.HONEY);
        }
    }
}
