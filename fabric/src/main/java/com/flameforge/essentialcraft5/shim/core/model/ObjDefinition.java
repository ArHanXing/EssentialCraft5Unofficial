package com.flameforge.essentialcraft5.shim.core.model;

import java.util.HashMap;
import java.util.Map;

import com.google.gson.JsonObject;

record ObjDefinition(String model, String override, boolean flipV, boolean cull, boolean shade, boolean emissive,
                     Map<String, Boolean> visibility) {
    static boolean supports(String loader) {
        return "forge:obj".equals(loader) || "neoforge:obj".equals(loader);
    }

    static ObjDefinition read(JsonObject json) {
        Map<String, Boolean> visibility = new HashMap<>();
        if (json.has("visibility")) {
            json.getAsJsonObject("visibility").entrySet().forEach(e -> visibility.put(e.getKey(), e.getValue().getAsBoolean()));
        }
        return new ObjDefinition(json.get("model").getAsString(),
                json.has("mtl_override") ? json.get("mtl_override").getAsString() : null,
                flag(json, "flip_v", false), flag(json, "automatic_culling", true),
                flag(json, "shade_quads", true), flag(json, "emissive_ambient", true), Map.copyOf(visibility));
    }

    private static boolean flag(JsonObject json, String name, boolean fallback) {
        return json.has(name) ? json.get(name).getAsBoolean() : fallback;
    }

    boolean visible(String part) {
        return visibility.getOrDefault(part, true);
    }

    String materialFile(String name) {
        if (name.contains(":")) {
            return name;
        }
        int start = Math.max(model.lastIndexOf('/'), model.indexOf(':')) + 1;
        return model.substring(0, start) + name;
    }
}
