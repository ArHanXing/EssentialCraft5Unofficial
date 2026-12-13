package com.flameforge.essentialcraft5.shim.core.model;

import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;

import com.google.gson.JsonArray;
import com.google.gson.JsonObject;

import static com.flameforge.essentialcraft5.shim.core.model.BlockLayerTable.Layer;

public final class BlockLayersTest {
    private static final String MOD = "essentialcraft5";

    public static void main(String[] args) {
        Path root = Path.of(args[0]);
        Path generated = root.resolve("fabric/src/generated/resources");
        Path assets = root.resolve("common/src/main/resources");
        Path common = root.resolve("common/src/generated/resources");
        List<String> warnings = new ArrayList<>();
        var table = new BlockLayerTable(MOD, List.of(generated, assets, common), warnings::add);
        Map<String, Layer> supplied = table.load();
        Map<String, Layer> derived = table.fromBlockStates();
        require(warnings.isEmpty(), warnings.toString());
        require(supplied.equals(derived), "清单与方块状态不一致");
        require(supplied.size() == 205, "方块总数 " + supplied.size());
        count(supplied, Layer.CUTOUT, 14);
        count(supplied, Layer.CUTOUT_MIPPED, 187);
        count(supplied, Layer.TRANSLUCENT, 4);
        require(supplied.get(MOD + ":ray_tower") == Layer.CUTOUT_MIPPED, "射线塔上下两层");
        require(supplied.get(MOD + ":vault_seal") == Layer.CUTOUT, "封印开闭状态");
        for (String name : List.of("hoanna_portal", "moon_well", "solar_prism", "void_glass")) {
            require(supplied.get(MOD + ":" + name) == Layer.TRANSLUCENT, name);
        }
        var fallback = new BlockLayerTable(MOD, List.of(assets, common), warnings::add);
        require(supplied.equals(fallback.load()) && warnings.size() == 1, "缺少生成清单时应按模型读取");
        require(supplied.equals(table.load()), "重复读取不应改变渲染层");
        for (String id : List.of("minecraft:air", "other:glass", MOD + ":../escape", MOD + ":/invalid")) {
            JsonObject invalid = new JsonObject();
            invalid.add("cutout", group(id));
            reject(table, invalid);
        }
        JsonObject duplicate = new JsonObject();
        duplicate.add("cutout", group(MOD + ":void_glass"));
        duplicate.add("translucent", group(MOD + ":void_glass"));
        reject(table, duplicate);
        JsonObject unknown = new JsonObject();
        unknown.add("unknown", group(MOD + ":void_glass"));
        reject(table, unknown);
        System.out.println("Block layers 205, cutout 14, cutout_mipped 187, translucent 4");
    }

    private static JsonArray group(String id) {
        JsonArray group = new JsonArray();
        group.add(id);
        return group;
    }

    private static void reject(BlockLayerTable table, JsonObject json) {
        try {
            table.readTable(json);
            throw new AssertionError(json.toString());
        } catch (IllegalArgumentException expected) {
            require(!expected.getMessage().isBlank(), "缺少非法清单诊断");
        }
    }

    private static void count(Map<String, Layer> layers, Layer layer, long expected) {
        long actual = layers.values().stream().filter(value -> value == layer).count();
        require(actual == expected, layer + " " + actual);
    }

    private static void require(boolean test, String message) {
        if (!test) {
            throw new AssertionError(message);
        }
    }
}
