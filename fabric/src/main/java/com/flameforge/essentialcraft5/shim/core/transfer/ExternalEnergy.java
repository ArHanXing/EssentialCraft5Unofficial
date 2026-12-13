package com.flameforge.essentialcraft5.shim.core.transfer;

import com.flameforge.essentialcraft5.shim.energy.IEnergyStorage;
import net.fabricmc.fabric.api.transfer.v1.transaction.Transaction;
import team.reborn.energy.api.EnergyStorage;

import java.util.function.BooleanSupplier;

public final class ExternalEnergy implements IEnergyStorage {
    private final EnergyStorage storage;
    private final BooleanSupplier available;

    public ExternalEnergy(EnergyStorage storage, BooleanSupplier available) {
        this.storage = storage;
        this.available = available;
    }

    @Override
    public int receiveEnergy(int amount, boolean simulate) {
        return transfer(amount, simulate, true);
    }

    @Override
    public int extractEnergy(int amount, boolean simulate) {
        return transfer(amount, simulate, false);
    }

    private int transfer(int amount, boolean simulate, boolean insert) {
        if (amount <= 0 || !available.getAsBoolean()) {
            return 0;
        }
        try (Transaction tx = Transaction.openNested(Transaction.getCurrentUnsafe())) {
            long moved = insert ? storage.insert(amount, tx) : storage.extract(amount, tx);
            if (moved < 0 || moved > amount) {
                throw new IllegalStateException("传输量超出请求范围");
            }
            if (!simulate) {
                tx.commit();
            }
            return (int) moved;
        }
    }

    @Override
    public int getEnergyStored() {
        return available.getAsBoolean() ? (int) Math.min(Integer.MAX_VALUE, storage.getAmount()) : 0;
    }

    @Override
    public int getMaxEnergyStored() {
        return available.getAsBoolean() ? (int) Math.min(Integer.MAX_VALUE, storage.getCapacity()) : 0;
    }

    @Override
    public boolean canExtract() {
        return available.getAsBoolean() && storage.supportsExtraction();
    }

    @Override
    public boolean canReceive() {
        return available.getAsBoolean() && storage.supportsInsertion();
    }
}
