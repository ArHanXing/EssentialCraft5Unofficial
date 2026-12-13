package com.flameforge.essentialcraft5.shim.common.conditions;

import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.google.gson.JsonSyntaxException;
import com.mojang.serialization.DynamicOps;
import net.fabricmc.loader.api.FabricLoader;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.util.GsonHelper;

public interface ICondition {
    static boolean conditionsMatched(DynamicOps<JsonElement> ops, JsonElement element) {
        if (!element.isJsonObject()) {
            return true;
        }
        JsonObject data = element.getAsJsonObject();
        return !data.has("neoforge:conditions") || matches(data, "neoforge:conditions", true);
    }

    private static boolean matches(JsonObject group, String key, boolean all) {
        for (JsonElement entry : GsonHelper.getAsJsonArray(group, key)) {
            if (test(GsonHelper.convertToJsonObject(entry, key)) != all) {
                return !all;
            }
        }
        return all;
    }

    private static boolean test(JsonObject condition) {
        String type = GsonHelper.getAsString(condition, "type");
        return switch (type) {
            case "neoforge:item_exists" -> {
                ResourceLocation item = ResourceLocation.tryParse(GsonHelper.getAsString(condition, "item"));
                yield item != null && BuiltInRegistries.ITEM.containsKey(item);
            }
            case "neoforge:mod_loaded" -> FabricLoader.getInstance().isModLoaded(GsonHelper.getAsString(condition, "modid"));
            case "neoforge:true" -> true;
            case "neoforge:false" -> false;
            case "neoforge:not" -> !test(GsonHelper.getAsJsonObject(condition, "value"));
            case "neoforge:and" -> matches(condition, "values", true);
            case "neoforge:or" -> matches(condition, "values", false);
            default -> throw new JsonSyntaxException("不支持的加载条件 " + type);
        };
    }
}
