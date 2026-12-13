package com.flameforge.essentialcraft5.shim.fml;

import com.flameforge.essentialcraft5.shim.bus.api.IEventBus;
import fuzs.forgeconfigapiport.fabric.api.neoforge.v4.NeoForgeConfigRegistry;
import net.neoforged.fml.config.IConfigSpec;
import net.neoforged.fml.config.ModConfig;

public class ModContainer {
    private final String modId;
    private final IEventBus eventBus;

    public ModContainer(String modId, IEventBus eventBus) {
        this.modId = modId;
        this.eventBus = eventBus;
    }

    public String getModId() {
        return modId;
    }

    public String getNamespace() {
        return modId;
    }

    public IEventBus getEventBus() {
        return eventBus;
    }

    // 文件名和键都照 NeoForge 的默认规则，换加载器后配置文件原样能用
    public void registerConfig(ModConfig.Type type, IConfigSpec spec) {
        NeoForgeConfigRegistry.INSTANCE.register(modId, type, spec);
    }

    public void registerConfig(ModConfig.Type type, IConfigSpec spec, String fileName) {
        NeoForgeConfigRegistry.INSTANCE.register(modId, type, spec, fileName);
    }
}
