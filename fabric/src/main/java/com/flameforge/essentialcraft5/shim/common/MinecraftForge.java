package com.flameforge.essentialcraft5.shim.common;

import com.flameforge.essentialcraft5.shim.core.ShimLoading;
import com.flameforge.essentialcraft5.shim.eventbus.api.IEventBus;

public final class MinecraftForge {
    public static final IEventBus EVENT_BUS = ShimLoading.GAME_BUS;

    private MinecraftForge() {
    }
}
