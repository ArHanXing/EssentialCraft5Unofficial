package com.flameforge.essentialcraft5.shim.fluids;

import net.minecraft.world.item.ItemStack;

public final class FluidActionResult {
    public static final FluidActionResult FAILURE = new FluidActionResult(ItemStack.EMPTY, false);
    private final ItemStack result;
    private final boolean success;

    FluidActionResult(ItemStack result, boolean success) {
        this.result = result;
        this.success = success;
    }

    public boolean isSuccess() {
        return success;
    }

    public ItemStack getResult() {
        return result;
    }
}
