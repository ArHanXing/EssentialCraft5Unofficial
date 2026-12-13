package com.flameforge.essentialcraft5.structure;

import net.minecraft.resources.ResourceLocation;
import org.jetbrains.annotations.Nullable;

import java.util.Map;
import java.util.Objects;
import java.util.Set;
import java.util.concurrent.ConcurrentHashMap;

// 登记发生在注册类加载时，两端都跑，早于资源加载，手册载入时一定查得到。
// 同一个 id 登记两次直接抛异常，两个模块撞名要当场发现。
public final class StructurePatterns {

    private static final Map<ResourceLocation, StructurePattern> BY_ID = new ConcurrentHashMap<>();

    private StructurePatterns() {
    }

    public static StructurePattern register(ResourceLocation id, StructurePattern pattern) {
        Objects.requireNonNull(id);
        Objects.requireNonNull(pattern);
        StructurePattern old = BY_ID.putIfAbsent(id, pattern);
        if (old != null && old != pattern) {
            throw new IllegalStateException("结构 " + id + " 登记了两次");
        }
        return pattern;
    }

    @Nullable
    public static StructurePattern get(ResourceLocation id) {
        return BY_ID.get(id);
    }

    @Nullable
    public static ResourceLocation idOf(StructurePattern pattern) {
        for (Map.Entry<ResourceLocation, StructurePattern> entry : BY_ID.entrySet()) {
            if (entry.getValue() == pattern) {
                return entry.getKey();
            }
        }
        return null;
    }

    public static Set<ResourceLocation> ids() {
        return Set.copyOf(BY_ID.keySet());
    }
}
