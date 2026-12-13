package com.flameforge.essentialcraft5.shim.common.extensions;

import com.flameforge.essentialcraft5.shim.common.EffectCure;
import com.flameforge.essentialcraft5.shim.core.interaction.InteractionFrame;
import net.minecraft.world.entity.LivingEntity;

public interface ILivingEntityExtension {
    default boolean removeEffectsCuredBy(EffectCure cure) {
        return InteractionFrame.cure((LivingEntity) this, cure);
    }
}
