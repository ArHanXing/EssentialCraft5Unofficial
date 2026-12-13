package com.flameforge.essentialcraft5.shim.fml;

import fuzs.forgeconfigapiport.api.config.v2.ForgeConfigRegistry;
import net.minecraftforge.fml.config.IConfigSpec;
import net.minecraftforge.fml.config.ModConfig;

public class ModLoadingContext {
    private static ModLoadingContext active;

    protected final String modId;

    protected ModLoadingContext(String modId) {
        this.modId = modId;
    }

    public static ModLoadingContext get() {
        if (active == null) {
            throw new IllegalStateException("模组还没开始构造");
        }
        return active;
    }

    protected static void setActive(ModLoadingContext context) {
        active = context;
    }

    public String getActiveNamespace() {
        return modId;
    }

    // 文件名和键都照 Forge 的默认规则，换加载器后配置文件原样能用
    public void registerConfig(ModConfig.Type type, IConfigSpec<?> spec) {
        ForgeConfigRegistry.INSTANCE.register(modId, type, spec);
    }

    public void registerConfig(ModConfig.Type type, IConfigSpec<?> spec, String fileName) {
        ForgeConfigRegistry.INSTANCE.register(modId, type, spec, fileName);
    }
}
