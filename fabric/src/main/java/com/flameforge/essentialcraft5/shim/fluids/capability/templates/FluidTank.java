package com.flameforge.essentialcraft5.shim.fluids.capability.templates;

import com.flameforge.essentialcraft5.shim.core.transfer.TransferScope;
import com.flameforge.essentialcraft5.shim.fluids.FluidStack;
import com.flameforge.essentialcraft5.shim.fluids.capability.IFluidHandler;
import net.minecraft.core.HolderLookup;
import net.minecraft.nbt.CompoundTag;

import java.util.function.Predicate;

public class FluidTank implements IFluidHandler {
    private final int capacity;
    private final Predicate<FluidStack> valid;
    private FluidStack content = FluidStack.EMPTY;

    public FluidTank(int capacity, Predicate<FluidStack> valid) {
        this.capacity = capacity;
        this.valid = valid;
    }

    public FluidStack getFluid() {
        return content;
    }

    public int getFluidAmount() {
        return content.getAmount();
    }

    public int getCapacity() {
        return capacity;
    }

    public int getSpace() {
        return capacity - getFluidAmount();
    }

    public boolean isEmpty() {
        return content.isEmpty();
    }

    public void setFluid(FluidStack fluid) {
        FluidStack previous = content;
        content = fluid.isEmpty() ? FluidStack.EMPTY : fluid.withAmount(Math.min(fluid.getAmount(), capacity));
        TransferScope.record(() -> content = previous, this::onContentsChanged);
    }

    public boolean isFluidValid(FluidStack stack) {
        return valid.test(stack);
    }

    @Override
    public int getTanks() {
        return 1;
    }

    @Override
    public FluidStack getFluidInTank(int tank) {
        return tank == 0 ? content : FluidStack.EMPTY;
    }

    @Override
    public int getTankCapacity(int tank) {
        return tank == 0 ? capacity : 0;
    }

    @Override
    public boolean isFluidValid(int tank, FluidStack stack) {
        return tank == 0 && isFluidValid(stack);
    }

    @Override
    public int fill(FluidStack resource, FluidAction action) {
        if (resource.isEmpty() || !isFluidValid(resource) || !isEmpty() && !content.isFluidEqual(resource)) {
            return 0;
        }
        int accepted = Math.min(capacity - getFluidAmount(), resource.getAmount());
        if (action.execute() && accepted > 0) {
            FluidStack previous = content;
            content = resource.withAmount(getFluidAmount() + accepted);
            TransferScope.record(() -> content = previous, this::onContentsChanged);
        }
        return accepted;
    }

    @Override
    public FluidStack drain(FluidStack resource, FluidAction action) {
        return content.isFluidEqual(resource) ? drain(resource.getAmount(), action) : FluidStack.EMPTY;
    }

    @Override
    public FluidStack drain(int amount, FluidAction action) {
        if (amount <= 0 || isEmpty()) {
            return FluidStack.EMPTY;
        }
        int taken = Math.min(amount, getFluidAmount());
        FluidStack result = content.withAmount(taken);
        if (action.execute()) {
            FluidStack previous = content;
            content = content.withAmount(getFluidAmount() - taken);
            TransferScope.record(() -> content = previous, this::onContentsChanged);
        }
        return result;
    }

    public CompoundTag writeToNBT(HolderLookup.Provider provider, CompoundTag data) {
        if (!isEmpty()) {
            data.put("Fluid", content.save(provider));
        }
        return data;
    }

    public FluidTank readFromNBT(HolderLookup.Provider provider, CompoundTag data) {
        content = FluidStack.parseOptional(provider, data.getCompound("Fluid"));
        return this;
    }

    protected void onContentsChanged() {
    }
}
