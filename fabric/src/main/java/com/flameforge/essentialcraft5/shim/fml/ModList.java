package com.flameforge.essentialcraft5.shim.fml;

import java.util.Optional;

import com.flameforge.essentialcraft5.shim.forgespi.language.IModFileInfo;
import net.fabricmc.loader.api.FabricLoader;
import net.fabricmc.loader.api.ModContainer;

public final class ModList {
    private static final ModList INSTANCE = new ModList();

    private ModList() {
    }

    public static ModList get() {
        return INSTANCE;
    }

    public boolean isLoaded(String modId) {
        return FabricLoader.getInstance().isModLoaded(modId);
    }

    public IModFileInfo getModFileById(String modId) {
        Optional<ModContainer> mod = FabricLoader.getInstance().getModContainer(modId);
        if (mod.isEmpty()) {
            return null;
        }
        ModContainer container = mod.get();
        // Forge 找不到时返回的路径同样不存在，调用方拿 Files.exists 判断
        return () -> path -> {
            String joined = String.join("/", path);
            return container.findPath(joined).orElseGet(() -> container.getRootPaths().get(0).resolve(joined));
        };
    }
}
