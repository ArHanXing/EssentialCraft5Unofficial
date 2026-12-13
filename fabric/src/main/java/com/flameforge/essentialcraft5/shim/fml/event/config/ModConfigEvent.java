package com.flameforge.essentialcraft5.shim.fml.event.config;

import com.flameforge.essentialcraft5.shim.core.ShimLoading;
import com.flameforge.essentialcraft5.shim.bus.api.Event;
import fuzs.forgeconfigapiport.fabric.api.neoforge.v4.NeoForgeModConfigEvents;
import net.neoforged.fml.config.ModConfig;

public abstract class ModConfigEvent extends Event {
    private final ModConfig config;

    private ModConfigEvent(ModConfig config) {
        this.config = config;
    }

    public ModConfig getConfig() {
        return config;
    }

    public static void register() {
        String modId = ShimLoading.MOD_ID;
        NeoForgeModConfigEvents.loading(modId).register(config -> ShimLoading.MOD_BUS.post(new Loading(config)));
        NeoForgeModConfigEvents.reloading(modId).register(config -> ShimLoading.MOD_BUS.post(new Reloading(config)));
        NeoForgeModConfigEvents.unloading(modId).register(config -> ShimLoading.MOD_BUS.post(new Unloading(config)));
    }

    public static final class Loading extends ModConfigEvent {
        public Loading(ModConfig config) {
            super(config);
        }
    }

    public static final class Reloading extends ModConfigEvent {
        public Reloading(ModConfig config) {
            super(config);
        }
    }

    public static final class Unloading extends ModConfigEvent {
        public Unloading(ModConfig config) {
            super(config);
        }
    }
}
