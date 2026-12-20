package com.flameforge.essentialcraft5.shim.core.damage;

import com.flameforge.essentialcraft5.shim.common.EffectCure;
import com.flameforge.essentialcraft5.shim.common.PortingLibCures;
import net.minecraft.world.effect.MobEffect;
import net.minecraft.world.effect.MobEffectCategory;
import net.minecraft.world.effect.MobEffectInstance;

import java.util.HashSet;
import java.util.Set;

public abstract class CureAwareEffect extends MobEffect {
    protected CureAwareEffect(MobEffectCategory category, int color) {
        super(category, color);
    }

    // 仅在自定义解药的效果上覆写外部入口，不能把本模组的对象放进对方的存档集合。
    public final void fillEffectCures(Set<Object> cures, MobEffectInstance instance) {
        Set<EffectCure> local = new HashSet<>();
        ec5$fillEffectCures(local, instance);
        for (EffectCure cure : local) {
            cures.add(PortingLibCures.isLoaded() ? PortingLibCures.resolve(cure) : cure);
        }
    }
}
