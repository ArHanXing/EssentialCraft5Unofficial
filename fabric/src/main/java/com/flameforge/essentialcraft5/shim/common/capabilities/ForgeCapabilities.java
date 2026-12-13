package com.flameforge.essentialcraft5.shim.common.capabilities;

import com.flameforge.essentialcraft5.shim.energy.IEnergyStorage;
import com.flameforge.essentialcraft5.shim.fluids.capability.IFluidHandler;
import com.flameforge.essentialcraft5.shim.items.IItemHandler;

public final class ForgeCapabilities {
    public static final Capability<IItemHandler> ITEM_HANDLER = register(IItemHandler.class);
    public static final Capability<IFluidHandler> FLUID_HANDLER = register(IFluidHandler.class);
    public static final Capability<IEnergyStorage> ENERGY = register(IEnergyStorage.class);

    private ForgeCapabilities() {
    }

    private static <T> Capability<T> register(Class<T> type) {
        Capability<T> capability = CapabilityManager.get(type);
        capability.register();
        return capability;
    }
}
