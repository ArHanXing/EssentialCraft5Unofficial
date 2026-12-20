package com.flameforge.essentialcraft5.shim.common.extensions;

import java.util.Set;

import com.flameforge.essentialcraft5.shim.common.EffectCure;
import com.flameforge.essentialcraft5.shim.common.EffectCures;
import net.minecraft.world.effect.MobEffectInstance;
import net.minecraft.world.effect.MobEffects;

public interface IMobEffectExtension {
    // 泛型擦除后，不同模组的解药集合会变成同一个方法签名。
    default void ec5$fillEffectCures(Set<EffectCure> cures, MobEffectInstance instance) {
        cures.addAll(EffectCures.DEFAULT_CURES);
        if (instance.getEffect().is(MobEffects.POISON)) {
            cures.add(EffectCures.HONEY);
        }
    }
}
