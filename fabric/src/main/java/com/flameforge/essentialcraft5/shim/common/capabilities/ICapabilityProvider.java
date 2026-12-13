package com.flameforge.essentialcraft5.shim.common.capabilities;

import com.flameforge.essentialcraft5.shim.common.util.LazyOptional;
import net.minecraft.core.Direction;

public interface ICapabilityProvider {
    <T> LazyOptional<T> getCapability(Capability<T> capability, Direction side);

    default <T> LazyOptional<T> getCapability(Capability<T> capability) {
        return getCapability(capability, null);
    }
}
