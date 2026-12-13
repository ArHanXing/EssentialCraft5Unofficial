package com.flameforge.essentialcraft5.config;

import com.electronwill.nightconfig.core.UnmodifiableConfig;
import com.google.gson.Gson;
import net.minecraftforge.common.ForgeConfigSpec;

import javax.annotation.Nonnull;
import javax.annotation.Nullable;
import java.util.Collections;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

// 客户端直接遍历规格就行：Forge 进服握手时把 SERVER 配置原样发给客户端，远程服热重载后由 S2CConfigResyncPacket 补发。
// 键名和 toml、datagen 导出的 guide/config_keys.json 一致；配置没加载时取默认值，查阅索引、GameTest 不该拿到空表。
public final class GuideConfigSnapshot {

    private static final Gson GSON = new Gson();

    private GuideConfigSnapshot() {
    }

    @Nonnull
    public static Map<String, String> capture() {
        return capture(ECConfig.spec());
    }

    @Nonnull
    public static Map<String, String> capture(@Nullable ForgeConfigSpec spec) {
        Map<String, String> out = new LinkedHashMap<>();
        if (spec != null) {
            walk(spec.getValues(), spec.isLoaded(), out);
        }
        return out;
    }

    private static void walk(UnmodifiableConfig config, boolean loaded, Map<String, String> out) {
        for (Object node : config.valueMap().values()) {
            if (node instanceof UnmodifiableConfig sub) {
                walk(sub, loaded, out);
            } else if (node instanceof ForgeConfigSpec.ConfigValue<?> value) {
                try {
                    out.put(String.join(".", value.getPath()), encode(loaded ? value.get() : value.getDefault()));
                } catch (RuntimeException ignored) {
                    // 值损坏 / 正好在卸载：跳过这一项，书里按「缺值」处理（警告色的 ?）
                }
            }
        }
    }

    private static String encode(Object value) {
        if (value instanceof List<?> list) {
            return GSON.toJson(list == null ? Collections.emptyList() : list);
        }
        if (value instanceof Enum<?> e) {
            return e.name();
        }
        return String.valueOf(value);
    }
}
