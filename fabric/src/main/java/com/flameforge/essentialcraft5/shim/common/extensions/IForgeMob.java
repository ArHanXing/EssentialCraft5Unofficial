package com.flameforge.essentialcraft5.shim.common.extensions;

public interface IForgeMob {
    default boolean isSpawnCancelled() {
        return ((MobSpawnAccess) this).ec5$isSpawnCancelled();
    }

    default void setSpawnCancelled(boolean cancel) {
        ((MobSpawnAccess) this).ec5$setSpawnCancelled(cancel);
    }
}
