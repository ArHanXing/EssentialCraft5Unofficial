package com.flameforge.essentialcraft5.datagen;

import com.electronwill.nightconfig.core.UnmodifiableConfig;
import com.flameforge.essentialcraft5.EssentialCraft5;
import com.flameforge.essentialcraft5.config.ECConfig;
import com.google.gson.JsonArray;
import com.google.gson.JsonObject;
import com.google.gson.JsonPrimitive;
import net.minecraft.data.CachedOutput;
import net.minecraft.data.DataProvider;
import net.minecraft.data.PackOutput;
import net.neoforged.neoforge.common.ModConfigSpec;
import net.neoforged.fml.config.ModConfig;

import java.nio.file.Path;
import java.util.List;
import java.util.concurrent.CompletableFuture;

// 离线校验脚本 tools/guide/validate_guide.py 读这份表查键名、类型、默认值和范围：解析 Java 源码时 defineListAllowEmpty 这类写法正则认不全。
// 加了、改了配置项要重跑 runData；表跟着 jar 走没有害处，手册加载器只读 guide/<语言>/ 下的文件。
public final class ConfigKeysProvider implements DataProvider {

    private final PackOutput output;

    public ConfigKeysProvider(PackOutput output) {
        this.output = output;
    }

    @Override
    public CompletableFuture<?> run(CachedOutput cache) {
        ModConfigSpec spec = serverSpec();
        JsonObject keys = new JsonObject();
        walk(spec, spec.getValues(), keys);
        if (keys.size() == 0) {
            throw new IllegalStateException("本模组的 SERVER 配置一项都没有，配置键表导不出来");
        }
        JsonObject root = new JsonObject();
        root.addProperty("_comment", "datagen (ConfigKeysProvider) output, do not edit. "
                + "Keys usable in guide {cfg:...} placeholders and cfg: conditions. / 研究手册 {cfg:} 与条件可用的配置键，由 runData 生成，别手改");
        root.add("keys", keys);
        Path target = output.getOutputFolder(PackOutput.Target.RESOURCE_PACK)
                .resolve(EssentialCraft5.MODID).resolve("guide").resolve("config_keys.json");
        return DataProvider.saveStable(cache, root, target);
    }

    private static ModConfigSpec serverSpec() {
        ModConfig config = ECConfig.serverConfig();
        if (config != null && config.getSpec() instanceof ModConfigSpec spec) {
            return spec;
        }
        throw new IllegalStateException("没找到 " + EssentialCraft5.MODID + " 的 SERVER 配置（ECConfig.register 没跑？）");
    }

    private static void walk(ModConfigSpec spec, UnmodifiableConfig values, JsonObject out) {
        for (Object node : values.valueMap().values()) {
            if (node instanceof UnmodifiableConfig sub) {
                walk(spec, sub, out);
            } else if (node instanceof ModConfigSpec.ConfigValue<?> value) {
                out.add(String.join(".", value.getPath()), describe(spec, value));
            }
        }
    }

    private static JsonObject describe(ModConfigSpec spec, ModConfigSpec.ConfigValue<?> value) {
        JsonObject o = new JsonObject();
        Object def = value.getDefault();
        String type;
        if (def instanceof Boolean) {
            type = "boolean";
        } else if (def instanceof Integer) {
            type = "int";
        } else if (def instanceof Long) {
            type = "long";
        } else if (def instanceof Double || def instanceof Float) {
            type = "double";
        } else if (def instanceof Enum<?>) {
            type = "enum";
        } else if (def instanceof String) {
            type = "string";
        } else if (def instanceof List<?>) {
            type = "list";
        } else {
            type = "other";
        }
        o.addProperty("type", type);
        o.add("default", json(def));
        if (def instanceof Enum<?> e) {
            JsonArray names = new JsonArray();
            for (Object c : e.getDeclaringClass().getEnumConstants()) {
                names.add(((Enum<?>) c).name());
            }
            o.add("values", names);
        }
        Object raw = spec.getSpec().get(value.getPath());
        if (raw instanceof ModConfigSpec.ValueSpec valueSpec) {
            ModConfigSpec.Range<?> range = valueSpec.getRange();
            if (range != null) {
                o.add("min", json(range.getMin()));
                o.add("max", json(range.getMax()));
            }
            // NeoForge 会在注释末尾补「 Default: …」「 Range: …」两行：默认值另有字段，去掉那行，范围行照旧留
            String comment = valueSpec.getComment();
            if (comment != null) {
                comment = comment.replaceAll("(?m)\\n? Default: [^\\n]*", "").replaceAll("(?m)^ Range: ", "Range: ").strip();
            }
            if (comment != null && !comment.isBlank()) {
                o.addProperty("comment", comment);
            }
        }
        return o;
    }

    private static com.google.gson.JsonElement json(Object v) {
        if (v instanceof Boolean b) {
            return new JsonPrimitive(b);
        }
        if (v instanceof Number n) {
            // 范围写成 ±Double.MAX_VALUE 以外的无穷大时 Gson 严格模式写不出来，退回字符串
            if ((n instanceof Double || n instanceof Float) && !Double.isFinite(n.doubleValue())) {
                return new JsonPrimitive(String.valueOf(n));
            }
            return new JsonPrimitive(n);
        }
        if (v instanceof Enum<?> e) {
            return new JsonPrimitive(e.name());
        }
        if (v instanceof List<?> list) {
            JsonArray array = new JsonArray();
            for (Object x : list) {
                array.add(json(x));
            }
            return array;
        }
        return new JsonPrimitive(String.valueOf(v));
    }

    @Override
    public String getName() {
        return "Guide config keys: " + EssentialCraft5.MODID;
    }
}
