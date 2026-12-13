package com.flameforge.essentialcraft5.shim.fml.javafmlmod;

import com.flameforge.essentialcraft5.shim.eventbus.api.IEventBus;
import com.flameforge.essentialcraft5.shim.fml.ModLoadingContext;

public class FMLJavaModLoadingContext extends ModLoadingContext {
    private final IEventBus modBus;

    public FMLJavaModLoadingContext(String modId, IEventBus modBus) {
        super(modId);
        this.modBus = modBus;
        setActive(this);
    }

    public static FMLJavaModLoadingContext get() {
        return (FMLJavaModLoadingContext) ModLoadingContext.get();
    }

    public IEventBus getModEventBus() {
        return modBus;
    }
}
