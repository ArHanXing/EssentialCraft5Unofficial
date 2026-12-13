package com.flameforge.essentialcraft5.shim.core.model;

import java.io.IOException;
import java.io.Reader;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.function.Consumer;

import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.google.gson.JsonParser;

final class BlockLayerTable {
    // 同一方块的多个状态只能共用一层，镂空和半透明状态优先于实心状态。
    enum Layer {
        SOLID, CUTOUT, CUTOUT_MIPPED, TRANSLUCENT;

        static Layer parse(String name) {
            return switch (name) {
                case "solid", "minecraft:solid" -> SOLID;
                case "cutout", "minecraft:cutout" -> CUTOUT;
                case "cutout_mipped", "minecraft:cutout_mipped" -> CUTOUT_MIPPED;
                case "translucent", "minecraft:translucent" -> TRANSLUCENT;
                default -> throw new IllegalArgumentException("未知渲染层 " + name);
            };
        }

        Layer merge(Layer other) {
            return compareTo(other) < 0 ? other : this;
        }
    }

    private final String namespace;
    private final List<Path> assets;
    private final Consumer<String> warning;
    private final Map<String, Layer> cache = new HashMap<>();

    BlockLayerTable(String namespace, List<Path> roots, Consumer<String> warning) {
        this.namespace = namespace;
        this.assets = roots.stream().map(root -> root.resolve("assets").resolve(namespace)).toList();
        this.warning = warning;
    }

    Map<String, Layer> load() {
        try {
            return readTable(read("render_layers.json"));
        } catch (IOException | RuntimeException e) {
            warning.accept("渲染层清单不可用，改从方块状态和模型读取：" + e.getMessage());
            return fromBlockStates();
        }
    }

    Map<String, Layer> readTable(JsonObject table) {
        Map<String, Layer> result = new HashMap<>();
        for (var group : table.entrySet()) {
            Layer layer = Layer.parse(group.getKey());
            for (JsonElement entry : group.getValue().getAsJsonArray()) {
                String id = entry.getAsString();
                if (!owned(id) || result.putIfAbsent(id, layer) != null) {
                    throw new IllegalArgumentException("无效或重复的方块 " + id);
                }
            }
        }
        if (result.isEmpty()) {
            throw new IllegalArgumentException("清单为空");
        }
        result.values().removeIf(layer -> layer == Layer.SOLID);
        return Map.copyOf(result);
    }

    Map<String, Layer> fromBlockStates() {
        Map<String, Layer> result = new HashMap<>();
        Set<String> seen = new HashSet<>();
        for (Path root : assets) {
            Path folder = root.resolve("blockstates");
            if (!Files.isDirectory(folder)) {
                continue;
            }
            try (var paths = Files.walk(folder)) {
                paths.filter(path -> path.toString().endsWith(".json") && Files.isRegularFile(path)).forEach(path -> {
                    String file = folder.relativize(path).toString().replace(path.getFileSystem().getSeparator(), "/");
                    String id = namespace + ":" + file.substring(0, file.length() - 5);
                    if (!owned(id) || !seen.add(id)) {
                        return;
                    }
                    try {
                        Layer layer = blockLayer(read("blockstates/" + file));
                        if (layer != Layer.SOLID) {
                            result.put(id, layer);
                        }
                    } catch (IOException | RuntimeException e) {
                        warning.accept("无法读取方块状态 " + id + "：" + e.getMessage());
                    }
                });
            } catch (IOException | RuntimeException e) {
                warning.accept("无法列出方块状态：" + e.getMessage());
            }
        }
        return Map.copyOf(result);
    }

    private Layer blockLayer(JsonObject state) {
        Layer layer = Layer.SOLID;
        if (state.has("variants")) {
            for (var variant : state.getAsJsonObject("variants").entrySet()) {
                layer = layer.merge(modelChoice(variant.getValue()));
            }
        }
        if (state.has("multipart")) {
            for (JsonElement part : state.getAsJsonArray("multipart")) {
                layer = layer.merge(modelChoice(part.getAsJsonObject().get("apply")));
            }
        }
        return layer;
    }

    private Layer modelChoice(JsonElement choice) {
        if (choice.isJsonArray()) {
            Layer layer = Layer.SOLID;
            for (JsonElement item : choice.getAsJsonArray()) {
                layer = layer.merge(modelChoice(item));
            }
            return layer;
        }
        return modelLayer(choice.getAsJsonObject().get("model").getAsString(), 0);
    }

    private Layer modelLayer(String id, int depth) {
        if (!owned(id)) {
            return Layer.SOLID;
        }
        Layer known = cache.get(id);
        if (known != null) {
            return known;
        }
        if (depth > 32) {
            throw new IllegalArgumentException("父模型嵌套过深 " + id);
        }
        Layer layer = Layer.SOLID;
        try {
            String name = id.substring(namespace.length() + 1);
            JsonObject model = read("models/" + name + ".json");
            if (model.has("render_type")) {
                layer = Layer.parse(model.get("render_type").getAsString());
            } else if (model.has("parent")) {
                layer = modelLayer(model.get("parent").getAsString(), depth + 1);
            }
        } catch (IOException | RuntimeException e) {
            warning.accept("无法读取模型 " + id + "：" + e.getMessage());
        }
        cache.put(id, layer);
        return layer;
    }

    private boolean owned(String id) {
        if (!id.startsWith(namespace + ":")) {
            return false;
        }
        String path = id.substring(namespace.length() + 1);
        return path.matches("[a-z0-9_.-]+(/[a-z0-9_.-]+)*") && !path.contains("..");
    }

    private JsonObject read(String name) throws IOException {
        for (Path root : assets) {
            Path file = root.resolve(name);
            if (Files.isRegularFile(file)) {
                try (Reader reader = Files.newBufferedReader(file)) {
                    return JsonParser.parseReader(reader).getAsJsonObject();
                }
            }
        }
        throw new IOException("缺少 " + name);
    }
}
