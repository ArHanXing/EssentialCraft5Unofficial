package com.flameforge.essentialcraft5.shim.fluids;

import net.minecraft.core.HolderLookup;
import net.minecraft.core.component.DataComponentPatch;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.NbtOps;
import net.minecraft.nbt.Tag;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.level.material.Fluid;
import net.minecraft.world.level.material.Fluids;

import java.util.Objects;

public final class FluidStack {
    public static final FluidStack EMPTY = new FluidStack(Fluids.EMPTY, 0);
    private final Fluid fluid;
    private final int amount;
    private final DataComponentPatch components;

    public FluidStack(Fluid fluid, int amount) {
        this(fluid, amount, DataComponentPatch.EMPTY);
    }

    public FluidStack(Fluid fluid, int amount, DataComponentPatch components) {
        this.fluid = Objects.requireNonNull(fluid);
        this.amount = fluid == Fluids.EMPTY ? 0 : Math.max(0, amount);
        this.components = Objects.requireNonNull(components);
    }

    public boolean isEmpty() {
        return amount == 0;
    }

    public Fluid getFluid() {
        return isEmpty() ? Fluids.EMPTY : fluid;
    }

    public int getAmount() {
        return amount;
    }

    public DataComponentPatch getComponentsPatch() {
        return components;
    }

    public boolean isFluidEqual(FluidStack other) {
        return fluid == other.fluid && components.equals(other.components);
    }

    public FluidStack copy() {
        return withAmount(amount);
    }

    public FluidStack withAmount(int count) {
        return count > 0 && !isEmpty() ? new FluidStack(fluid, count, components) : EMPTY;
    }

    public CompoundTag save(HolderLookup.Provider provider) {
        if (isEmpty()) {
            throw new IllegalStateException("不能保存空流体");
        }
        CompoundTag data = new CompoundTag();
        data.putString("id", BuiltInRegistries.FLUID.getKey(fluid).toString());
        data.putInt("amount", amount);
        if (!components.isEmpty()) {
            data.put("components", DataComponentPatch.CODEC.encodeStart(
                    provider.createSerializationContext(NbtOps.INSTANCE), components).getOrThrow());
        }
        return data;
    }

    public static FluidStack parseOptional(HolderLookup.Provider provider, CompoundTag data) {
        ResourceLocation id = ResourceLocation.tryParse(data.getString("id"));
        Fluid fluid = id == null ? Fluids.EMPTY : BuiltInRegistries.FLUID.getOptional(id).orElse(Fluids.EMPTY);
        int amount = data.getInt("amount");
        if (fluid == Fluids.EMPTY || amount <= 0) {
            return EMPTY;
        }
        Tag patch = data.get("components");
        if (patch == null) {
            return new FluidStack(fluid, amount);
        }
        return DataComponentPatch.CODEC.parse(provider.createSerializationContext(NbtOps.INSTANCE), patch)
                .result().map(components -> new FluidStack(fluid, amount, components)).orElse(EMPTY);
    }
}
