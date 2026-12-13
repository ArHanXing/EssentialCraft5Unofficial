package com.flameforge.essentialcraft5.shim.core.transfer;

import com.flameforge.essentialcraft5.shim.energy.IEnergyStorage;
import net.fabricmc.fabric.api.transfer.v1.transaction.TransactionContext;
import team.reborn.energy.api.EnergyStorage;

import java.util.function.BooleanSupplier;

final class EnergyPort implements EnergyStorage {
    private final IEnergyStorage handler;
    private final BooleanSupplier available;

    EnergyPort(IEnergyStorage handler, BooleanSupplier available) {
        this.handler = handler;
        this.available = available;
    }

    @Override
    public boolean supportsExtraction() {
        return available.getAsBoolean() && handler.canExtract();
    }

    @Override
    public boolean supportsInsertion() {
        return false;
    }

    @Override
    public long insert(long amount, TransactionContext tx) {
        if (amount < 0) {
            throw new IllegalArgumentException("能量不能为负");
        }
        return 0;
    }

    @Override
    public long extract(long amount, TransactionContext tx) {
        if (amount < 0) {
            throw new IllegalArgumentException("能量不能为负");
        }
        if (!supportsExtraction()) {
            return 0;
        }
        int requested = (int) Math.min(amount, Integer.MAX_VALUE);
        return TransferScope.run(tx, () -> handler.extractEnergy(requested, false));
    }

    @Override
    public long getAmount() {
        return available.getAsBoolean() ? handler.getEnergyStored() : 0;
    }

    @Override
    public long getCapacity() {
        return handler.getMaxEnergyStored();
    }
}
