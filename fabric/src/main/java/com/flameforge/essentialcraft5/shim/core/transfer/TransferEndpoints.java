package com.flameforge.essentialcraft5.shim.core.transfer;

import com.flameforge.essentialcraft5.shim.capabilities.BlockCapability;
import com.flameforge.essentialcraft5.shim.capabilities.Capabilities;
import com.flameforge.essentialcraft5.shim.capabilities.CapabilityLifetime;
import com.flameforge.essentialcraft5.shim.items.IItemHandler;
import net.fabricmc.fabric.api.event.lifecycle.v1.ServerBlockEntityEvents;
import net.fabricmc.fabric.api.transfer.v1.context.ContainerItemContext;
import net.fabricmc.fabric.api.transfer.v1.fluid.FluidStorage;
import net.fabricmc.fabric.api.transfer.v1.item.ItemStorage;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.state.BlockState;
import org.jetbrains.annotations.Nullable;
import team.reborn.energy.api.EnergyStorage;

import java.util.function.BooleanSupplier;

import static com.flameforge.essentialcraft5.shim.capabilities.CapabilityLifetime.local;

public final class TransferEndpoints {
    private TransferEndpoints() {
    }

    public static void register() {
        ServerBlockEntityEvents.BLOCK_ENTITY_LOAD.register((entity, level) -> CapabilityLifetime.load(entity));
        ServerBlockEntityEvents.BLOCK_ENTITY_UNLOAD.register((entity, level) -> CapabilityLifetime.unload(entity));
        ItemStorage.SIDED.registerFallback((level, pos, state, entity, side) -> {
            if (!local(entity)) {
                return null;
            }
            var handler = Capabilities.ItemHandler.BLOCK.findProvider(entity, side);
            return handler == null ? null : new ItemPort(handler, CapabilityLifetime.available(entity));
        });
        FluidStorage.SIDED.registerFallback((level, pos, state, entity, side) -> {
            if (!local(entity)) {
                return null;
            }
            var handler = Capabilities.FluidHandler.BLOCK.findProvider(entity, side);
            return handler == null ? null : new LavaPort(handler, CapabilityLifetime.available(entity));
        });
        EnergyStorage.SIDED.registerFallback((level, pos, state, entity, side) -> {
            if (!local(entity)) {
                return null;
            }
            var handler = Capabilities.EnergyStorage.BLOCK.findProvider(entity, side);
            return handler == null ? null : new EnergyPort(handler, CapabilityLifetime.available(entity));
        });
    }

    public static <T, C> @Nullable T external(Level level, BlockPos pos, BlockState state, @Nullable BlockEntity entity,
                                              BlockCapability<T, C> capability, C context) {
        if (local(entity) || capability != Capabilities.ItemHandler.BLOCK && capability != Capabilities.FluidHandler.BLOCK
                && capability != Capabilities.EnergyStorage.BLOCK) {
            return null;
        }
        Direction side = (Direction) context;
        BlockPos fixed = pos.immutable();
        BooleanSupplier available = entity == null
                ? () -> level.isLoaded(fixed) && level.getBlockState(fixed) == state
                : CapabilityLifetime.available(entity);
        if (capability == Capabilities.ItemHandler.BLOCK) {
            var storage = ItemStorage.SIDED.find(level, fixed, state, entity, side);
            return storage == null ? null : capability.typeClass().cast(new ExternalItems(storage, available, null));
        }
        if (capability == Capabilities.FluidHandler.BLOCK) {
            var storage = FluidStorage.SIDED.find(level, fixed, state, entity, side);
            return storage == null ? null : capability.typeClass().cast(new ExternalFluids(storage, available));
        }
        var storage = EnergyStorage.SIDED.find(level, fixed, state, entity, side);
        return storage == null ? null : capability.typeClass().cast(new ExternalEnergy(storage, available));
    }

    public static @Nullable IItemHandler container(ItemStack stack) {
        if (stack.getCount() != 1) {
            return null;
        }
        StackSlot slot = new StackSlot(stack);
        var storage = ContainerItemContext.ofSingleSlot(slot).find(ItemStorage.ITEM);
        return storage == null ? null : new ExternalItems(storage, slot::available, slot);
    }
}
