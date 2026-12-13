package com.flameforge.essentialcraft5.shim.common.extensions;

import net.minecraft.nbt.CompoundTag;

public interface EntityDataAccess {
    CompoundTag ec5$persistentData();

    boolean ec5$added();

    void ec5$setAdded(boolean added);

    void ec5$revive();
}
