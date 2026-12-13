package com.flameforge.essentialcraft5.shim.capabilities;

import org.jetbrains.annotations.Nullable;

@FunctionalInterface
public interface ICapabilityProvider<O, C, T> {
    @Nullable T getCapability(O object, C context);
}
