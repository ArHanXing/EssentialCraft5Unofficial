package com.flameforge.essentialcraft5.shim.capabilities;

import com.flameforge.essentialcraft5.shim.energy.IEnergyStorage;
import com.flameforge.essentialcraft5.shim.fluids.capability.IFluidHandler;
import com.flameforge.essentialcraft5.shim.items.IItemHandler;
import net.minecraft.core.Direction;
import net.minecraft.resources.ResourceLocation;

public final class Capabilities {
    private Capabilities() {
    }

    private static ResourceLocation id(String path) {
        return ResourceLocation.fromNamespaceAndPath("neoforge", path);
    }

    public static final class ItemHandler {
        public static final BlockCapability<IItemHandler, Direction> BLOCK = BlockCapability.createSided(id("item_handler"), IItemHandler.class);
        public static final ItemCapability<IItemHandler, Void> ITEM = ItemCapability.createVoid(id("item_handler"), IItemHandler.class);

        private ItemHandler() {
        }
    }

    public static final class FluidHandler {
        public static final BlockCapability<IFluidHandler, Direction> BLOCK = BlockCapability.createSided(id("fluid_handler"), IFluidHandler.class);

        private FluidHandler() {
        }
    }

    public static final class EnergyStorage {
        public static final BlockCapability<IEnergyStorage, Direction> BLOCK = BlockCapability.createSided(id("energy"), IEnergyStorage.class);

        private EnergyStorage() {
        }
    }
}
