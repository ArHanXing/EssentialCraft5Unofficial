package com.flameforge.essentialcraft5.api;

import net.minecraft.core.Direction;
import net.neoforged.neoforge.energy.IEnergyStorage;
import net.neoforged.neoforge.fluids.capability.IFluidHandler;
import net.neoforged.neoforge.items.IItemHandler;
import org.jetbrains.annotations.Nullable;

/**
 * {@link ECCapabilities#register} 给本模组全部方块实体和实体类型登记一遍，查询时转到这里，返回 null 就是没有。
 * 实体只看 {@link #mruCapability}，side 恒为 null。
 */
public interface ICapabilityHost {

    @Nullable
    default IMRUHandler mruCapability(@Nullable Direction side) {
        return null;
    }

    @Nullable
    default IESPEHandler espeCapability(@Nullable Direction side) {
        return null;
    }

    @Nullable
    default IItemHandler itemCapability(@Nullable Direction side) {
        return null;
    }

    @Nullable
    default IFluidHandler fluidCapability(@Nullable Direction side) {
        return null;
    }

    @Nullable
    default IEnergyStorage energyCapability(@Nullable Direction side) {
        return null;
    }
}
