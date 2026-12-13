package com.flameforge.essentialcraft5.shim.common;

import com.flameforge.essentialcraft5.shim.core.ShimLoading;
import com.flameforge.essentialcraft5.shim.bus.api.IEventBus;

public final class NeoForge {
    public static final IEventBus EVENT_BUS = ShimLoading.GAME_BUS;

    private NeoForge() {
    }
}
