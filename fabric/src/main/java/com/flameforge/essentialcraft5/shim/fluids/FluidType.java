package com.flameforge.essentialcraft5.shim.fluids;

import net.minecraft.network.chat.Component;
import net.minecraft.world.level.material.Fluid;

public record FluidType(Fluid fluid) {
    public Component getDescription() {
        return fluid.defaultFluidState().createLegacyBlock().getBlock().getName();
    }
}
