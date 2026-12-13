package com.flameforge.essentialcraft5.shim.core.transfer;

import com.flameforge.essentialcraft5.shim.common.capabilities.Capability;
import com.flameforge.essentialcraft5.shim.common.capabilities.ForgeCapabilities;
import com.flameforge.essentialcraft5.shim.common.util.LazyOptional;
import com.flameforge.essentialcraft5.shim.core.ShimLoading;
import net.fabricmc.fabric.api.event.lifecycle.v1.ServerBlockEntityEvents;
import net.fabricmc.fabric.api.transfer.v1.fluid.FluidStorage;
import net.fabricmc.fabric.api.transfer.v1.item.ItemStorage;
import net.minecraft.core.Direction;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.level.block.entity.BlockEntity;
import team.reborn.energy.api.EnergyStorage;

public final class TransferEndpoints {
    private TransferEndpoints() {
    }

    private static boolean local(BlockEntity entity) {
        if (entity == null) {
            return false;
        }
        ResourceLocation key = BuiltInRegistries.BLOCK_ENTITY_TYPE.getKey(entity.getType());
        return key != null && key.getNamespace().equals(ShimLoading.MOD_ID);
    }

    public interface Lifetime {
        long ec5$epoch();

        boolean ec5$setLoaded(boolean loaded);
    }

    public static void load(BlockEntity entity) {
        if (local(entity) && ((Lifetime) entity).ec5$setLoaded(true)) {
            entity.onLoad();
        }
    }

    public static void unload(BlockEntity entity) {
        if (local(entity) && ((Lifetime) entity).ec5$setLoaded(false)) {
            entity.onChunkUnloaded();
        }
    }

    private static java.util.function.BooleanSupplier available(BlockEntity entity, LazyOptional<?> cap) {
        Lifetime lifetime = (Lifetime) entity;
        long epoch = lifetime.ec5$epoch();
        return () -> cap.isPresent() && !entity.isRemoved() && lifetime.ec5$epoch() == epoch && (epoch & 1) != 0;
    }

    public static void register() {
        ServerBlockEntityEvents.BLOCK_ENTITY_LOAD.register((entity, level) -> load(entity));
        ServerBlockEntityEvents.BLOCK_ENTITY_UNLOAD.register((entity, level) -> unload(entity));
        ItemStorage.SIDED.registerFallback((level, pos, state, entity, side) -> {
            if (!local(entity)) {
                return null;
            }
            var cap = entity.getCapability(ForgeCapabilities.ITEM_HANDLER, side);
            return cap.resolve().map(handler -> new ItemPort(handler, available(entity, cap))).orElse(null);
        });
        FluidStorage.SIDED.registerFallback((level, pos, state, entity, side) -> {
            if (!local(entity)) {
                return null;
            }
            var cap = entity.getCapability(ForgeCapabilities.FLUID_HANDLER, side);
            return cap.resolve().map(handler -> new LavaPort(handler, available(entity, cap))).orElse(null);
        });
        EnergyStorage.SIDED.registerFallback((level, pos, state, entity, side) -> {
            if (!local(entity)) {
                return null;
            }
            var cap = entity.getCapability(ForgeCapabilities.ENERGY, side);
            return cap.resolve().map(handler -> new EnergyPort(handler, available(entity, cap))).orElse(null);
        });
    }

    public static <T> LazyOptional<T> external(BlockEntity entity, Capability<T> type, Direction side) {
        if (entity.isRemoved() || entity.getLevel() == null || local(entity)) {
            return LazyOptional.empty();
        }
        if (type == ForgeCapabilities.ITEM_HANDLER) {
            var storage = ItemStorage.SIDED.find(entity.getLevel(), entity.getBlockPos(), entity.getBlockState(), entity, side);
            if (storage != null) {
                var level = entity.getLevel();
                var pos = entity.getBlockPos().immutable();
                return LazyOptional.of(() -> new ExternalItems(storage,
                        () -> !entity.isRemoved() && level.isLoaded(pos) && level.getBlockEntity(pos) == entity)).cast();
            }
        } else if (type == ForgeCapabilities.ENERGY) {
            var energy = EnergyStorage.SIDED.find(entity.getLevel(), entity.getBlockPos(), entity.getBlockState(), entity, side);
            if (energy != null) {
                return LazyOptional.of(() -> new ExternalEnergy(energy)).cast();
            }
        }
        return LazyOptional.empty();
    }
}
