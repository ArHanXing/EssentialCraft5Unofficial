package com.flameforge.essentialcraft5.shim.energy;

public class EnergyStorage implements IEnergyStorage {
    protected int energy;
    protected final int capacity;
    protected final int maxReceive;
    protected final int maxExtract;

    public EnergyStorage(int capacity, int maxReceive, int maxExtract) {
        this.capacity = capacity;
        this.maxReceive = maxReceive;
        this.maxExtract = maxExtract;
    }

    @Override
    public int receiveEnergy(int amount, boolean simulate) {
        int accepted = Math.max(0, Math.min(amount, Math.min(maxReceive, capacity - energy)));
        if (!simulate) {
            energy += accepted;
        }
        return accepted;
    }

    @Override
    public int extractEnergy(int amount, boolean simulate) {
        int given = Math.max(0, Math.min(amount, Math.min(maxExtract, energy)));
        if (!simulate) {
            energy -= given;
        }
        return given;
    }

    @Override
    public int getEnergyStored() {
        return energy;
    }

    @Override
    public int getMaxEnergyStored() {
        return capacity;
    }

    @Override
    public boolean canExtract() {
        return maxExtract > 0;
    }

    @Override
    public boolean canReceive() {
        return maxReceive > 0;
    }
}
