package com.flameforge.essentialcraft5.shim.core.transfer;

import com.flameforge.essentialcraft5.shim.fluids.FluidStack;
import com.flameforge.essentialcraft5.shim.fluids.FluidUtil;
import com.flameforge.essentialcraft5.shim.fluids.capability.IFluidHandler;
import net.fabricmc.fabric.api.transfer.v1.fluid.FluidVariant;
import net.fabricmc.fabric.api.transfer.v1.storage.StoragePreconditions;
import net.fabricmc.fabric.api.transfer.v1.storage.base.SingleSlotStorage;
import net.fabricmc.fabric.api.transfer.v1.transaction.TransactionContext;

import java.util.function.BooleanSupplier;

final class LavaPort implements SingleSlotStorage<FluidVariant> {
    private final IFluidHandler tank;
    private final BooleanSupplier available;

    LavaPort(IFluidHandler tank, BooleanSupplier available) {
        this.tank = tank;
        this.available = available;
    }

    @Override
    public long insert(FluidVariant resource, long amount, TransactionContext tx) {
        StoragePreconditions.notBlankNotNegative(resource, amount);
        if (!available.getAsBoolean() || amount < FluidUtil.MILLIBUCKET) {
            return 0;
        }
        int units = (int) Math.min(Integer.MAX_VALUE, amount / FluidUtil.MILLIBUCKET);
        FluidStack stack = new FluidStack(resource.getFluid(), units, resource.getComponents());
        return TransferScope.run(tx, () -> tank.fill(stack, IFluidHandler.FluidAction.EXECUTE) * FluidUtil.MILLIBUCKET);
    }

    @Override
    public boolean supportsExtraction() {
        return false;
    }

    @Override
    public long extract(FluidVariant resource, long amount, TransactionContext tx) {
        StoragePreconditions.notBlankNotNegative(resource, amount);
        return 0;
    }

    @Override
    public boolean isResourceBlank() {
        return !available.getAsBoolean() || tank.getFluidInTank(0).isEmpty();
    }

    @Override
    public FluidVariant getResource() {
        if (isResourceBlank()) {
            return FluidVariant.blank();
        }
        FluidStack fluid = tank.getFluidInTank(0);
        return FluidVariant.of(fluid.getFluid(), fluid.getComponentsPatch());
    }

    @Override
    public long getAmount() {
        return available.getAsBoolean() ? tank.getFluidInTank(0).getAmount() * FluidUtil.MILLIBUCKET : 0;
    }

    @Override
    public long getCapacity() {
        return tank.getTankCapacity(0) * FluidUtil.MILLIBUCKET;
    }
}
