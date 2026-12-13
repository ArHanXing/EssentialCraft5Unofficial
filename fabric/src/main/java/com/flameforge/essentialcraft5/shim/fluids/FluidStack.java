package com.flameforge.essentialcraft5.shim.fluids;

import net.minecraft.nbt.CompoundTag;
import net.minecraft.world.level.material.Fluid;
import net.minecraft.world.level.material.Fluids;

import java.util.Objects;

public final class FluidStack {
    public static final FluidStack EMPTY = new FluidStack(Fluids.EMPTY, 0);
    private final Fluid fluid;
    private final int amount;
    private final CompoundTag tag;

    public FluidStack(Fluid fluid, int amount) {
        this(fluid, amount, null);
    }

    public FluidStack(Fluid fluid, int amount, CompoundTag tag) {
        this.fluid = Objects.requireNonNull(fluid);
        this.amount = Math.max(0, amount);
        this.tag = tag == null ? null : tag.copy();
    }

    public boolean isEmpty() {
        return amount == 0 || fluid == Fluids.EMPTY;
    }

    public Fluid getFluid() {
        return fluid;
    }

    public int getAmount() {
        return amount;
    }

    public CompoundTag getTag() {
        return tag == null ? null : tag.copy();
    }

    public boolean isFluidEqual(FluidStack other) {
        return fluid == other.fluid && Objects.equals(tag, other.tag);
    }

    public FluidStack copy() {
        return withAmount(amount);
    }

    public FluidStack withAmount(int count) {
        return count > 0 ? new FluidStack(fluid, count, tag) : EMPTY;
    }
}
