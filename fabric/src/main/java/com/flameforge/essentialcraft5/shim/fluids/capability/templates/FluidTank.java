package com.flameforge.essentialcraft5.shim.fluids.capability.templates;

import com.flameforge.essentialcraft5.shim.core.transfer.TransferScope;
import com.flameforge.essentialcraft5.shim.fluids.FluidStack;
import com.flameforge.essentialcraft5.shim.fluids.capability.IFluidHandler;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.Tag;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.level.material.Fluid;
import net.minecraft.world.level.material.Fluids;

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
        content = fluid.isEmpty() ? FluidStack.EMPTY : fluid.withAmount(Math.min(fluid.getAmount(), capacity));
        onContentsChanged();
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

    public CompoundTag writeToNBT(CompoundTag data) {
        data.putString("FluidName", BuiltInRegistries.FLUID.getKey(content.getFluid()).toString());
        data.putInt("Amount", getFluidAmount());
        CompoundTag extra = content.getTag();
        if (extra != null) {
            data.put("Tag", extra);
        }
        return data;
    }

    public FluidTank readFromNBT(CompoundTag data) {
        ResourceLocation id = ResourceLocation.tryParse(data.getString("FluidName"));
        Fluid fluid = id == null ? Fluids.EMPTY : BuiltInRegistries.FLUID.getOptional(id).orElse(Fluids.EMPTY);
        CompoundTag extra = data.contains("Tag", Tag.TAG_COMPOUND) ? data.getCompound("Tag") : null;
        int amount = Math.min(capacity, data.getInt("Amount"));
        content = fluid == Fluids.EMPTY || amount <= 0 ? FluidStack.EMPTY : new FluidStack(fluid, amount, extra);
        return this;
    }

    protected void onContentsChanged() {
    }
}
