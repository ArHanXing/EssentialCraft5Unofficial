package com.flameforge.essentialcraft5.shim.common.extensions;

import com.flameforge.essentialcraft5.shim.capabilities.BlockCapability;
import com.flameforge.essentialcraft5.shim.capabilities.CapabilityListeners;
import com.flameforge.essentialcraft5.shim.capabilities.ICapabilityInvalidationListener;
import net.minecraft.core.BlockPos;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.state.BlockState;
import org.jetbrains.annotations.Nullable;

public interface ILevelExtension {
    default <T, C> @Nullable T getCapability(BlockCapability<T, C> capability, BlockPos pos, @Nullable BlockState state,
                                              @Nullable BlockEntity entity, C context) {
        return capability.getCapability((Level) this, pos, state, entity, context);
    }

    default <T, C> @Nullable T getCapability(BlockCapability<T, C> capability, BlockPos pos, C context) {
        return getCapability(capability, pos, null, null, context);
    }

    default <T> @Nullable T getCapability(BlockCapability<T, Void> capability, BlockPos pos) {
        return getCapability(capability, pos, null);
    }

    default void registerCapabilityListener(BlockPos pos, ICapabilityInvalidationListener listener) {
        CapabilityListeners.of((Level) this).register(pos, listener);
    }

    default void invalidateCapabilities(BlockPos pos) {
        CapabilityListeners.of((Level) this).invalidate(pos);
    }
}
