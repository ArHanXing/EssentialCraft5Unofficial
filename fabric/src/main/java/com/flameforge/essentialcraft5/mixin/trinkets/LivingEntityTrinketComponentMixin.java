package com.flameforge.essentialcraft5.mixin.trinkets;

import com.flameforge.essentialcraft5.shim.core.trinkets.SealedTrinketView;
import com.flameforge.essentialcraft5.shim.core.trinkets.TrinketSeal;
import dev.emi.trinkets.api.LivingEntityTrinketComponent;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Unique;

@Mixin(LivingEntityTrinketComponent.class)
abstract class LivingEntityTrinketComponentMixin implements TrinketSeal.ViewHolder {
    @Unique private SealedTrinketView ec5$view;

    @Override
    public SealedTrinketView ec5$sealedView() {
        if (ec5$view == null) {
            ec5$view = new SealedTrinketView((LivingEntityTrinketComponent) (Object) this);
        }
        return ec5$view;
    }
}
