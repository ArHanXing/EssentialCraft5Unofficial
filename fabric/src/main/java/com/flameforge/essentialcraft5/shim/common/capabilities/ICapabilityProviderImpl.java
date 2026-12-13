package com.flameforge.essentialcraft5.shim.common.capabilities;

import com.flameforge.essentialcraft5.shim.common.util.LazyOptional;
import com.flameforge.essentialcraft5.shim.core.transfer.TransferEndpoints;
import net.minecraft.core.Direction;
import net.minecraft.world.level.block.entity.BlockEntity;

public interface ICapabilityProviderImpl extends ICapabilityProvider {
    default CapabilityDispatcher ec5$capabilities() {
        return CapabilityDispatcher.EMPTY;
    }

    @Override
    default <T> LazyOptional<T> getCapability(Capability<T> capability, Direction side) {
        LazyOptional<T> own = ec5$capabilities().find(capability, side);
        if (own.isPresent() || !(this instanceof BlockEntity block)) {
            return own;
        }
        return TransferEndpoints.external(block, capability, side);
    }

    default void invalidateCaps() {
        ec5$capabilities().invalidate();
    }

    default void reviveCaps() {
        ec5$capabilities().revive();
    }
}
