package com.flameforge.essentialcraft5.shim.capabilities;

@FunctionalInterface
public interface ICapabilityInvalidationListener {
    boolean onInvalidate();
}
