package com.flameforge.essentialcraft5.shim.common.extensions;

import com.flameforge.essentialcraft5.shim.fluids.FluidType;
import net.minecraft.world.level.material.Fluid;

public interface IForgeFluid {
    default FluidType getFluidType() {
        return new FluidType((Fluid) this);
    }
}
