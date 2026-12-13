package com.flameforge.essentialcraft5.shim.core.worldgen;

import com.flameforge.essentialcraft5.shim.core.ShimLoading;
import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import net.fabricmc.fabric.api.biome.v1.BiomeModifications;
import net.fabricmc.fabric.api.biome.v1.BiomeSelectors;
import net.fabricmc.fabric.api.biome.v1.ModificationPhase;
import net.fabricmc.loader.api.FabricLoader;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.core.registries.Registries;
import net.minecraft.resources.ResourceKey;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.tags.TagKey;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.level.levelgen.GenerationStep;

import java.io.IOException;
import java.io.UncheckedIOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.Locale;

public final class BiomeChanges {
    private BiomeChanges() {
    }

    public static void register() {
        var mod = FabricLoader.getInstance().getModContainer(ShimLoading.MOD_ID).orElseThrow();
        Path folder = mod.findPath("data/" + ShimLoading.MOD_ID + "/neoforge/biome_modifier").orElseThrow();
        try (var files = Files.list(folder)) {
            for (Path path : files.filter(p -> p.toString().endsWith(".json")).sorted().toList()) {
                String name = path.getFileName().toString();
                register(ResourceLocation.fromNamespaceAndPath(ShimLoading.MOD_ID, name.substring(0, name.length() - 5)),
                        JsonParser.parseString(Files.readString(path)).getAsJsonObject());
            }
        } catch (IOException failure) {
            throw new UncheckedIOException(failure);
        }
    }

    private static void register(ResourceLocation id, JsonObject rule) {
        String biome = rule.get("biomes").getAsString();
        var selector = biome.startsWith("#")
                ? BiomeSelectors.tag(TagKey.create(Registries.BIOME, ResourceLocation.parse(biome.substring(1))))
                : BiomeSelectors.includeByKey(ResourceKey.create(Registries.BIOME, ResourceLocation.parse(biome)));
        switch (rule.get("type").getAsString()) {
            case "neoforge:add_features" -> {
                var step = GenerationStep.Decoration.valueOf(rule.get("step").getAsString().toUpperCase(Locale.ROOT));
                JsonElement features = rule.get("features");
                if (features.isJsonArray()) {
                    features.getAsJsonArray().forEach(feature -> BiomeModifications.addFeature(selector, step,
                            ResourceKey.create(Registries.PLACED_FEATURE, ResourceLocation.parse(feature.getAsString()))));
                } else {
                    BiomeModifications.addFeature(selector, step,
                            ResourceKey.create(Registries.PLACED_FEATURE, ResourceLocation.parse(features.getAsString())));
                }
            }
            case "neoforge:add_spawns" -> {
                var data = rule.getAsJsonObject("spawners");
                var type = entity(data.get("type").getAsString());
                BiomeModifications.addSpawn(selector, type.getCategory(), type, data.get("weight").getAsInt(),
                        data.get("minCount").getAsInt(), data.get("maxCount").getAsInt());
            }
            case "essentialcraft5:add_spawn_costs" -> {
                var change = BiomeModifications.create(id);
                for (var entry : rule.getAsJsonObject("spawn_costs").entrySet()) {
                    var type = entity(entry.getKey());
                    JsonObject cost = entry.getValue().getAsJsonObject();
                    double charge = cost.get("charge").getAsDouble();
                    double budget = cost.get("energy_budget").getAsDouble();
                    change.add(ModificationPhase.ADDITIONS, selector, context ->
                            context.getSpawnSettings().setSpawnCost(type, charge, budget));
                }
            }
            default -> throw new IllegalArgumentException("未知的群系修改器 " + id);
        }
    }

    private static EntityType<?> entity(String name) {
        return BuiltInRegistries.ENTITY_TYPE.getOptional(ResourceLocation.parse(name))
                .orElseThrow(() -> new IllegalArgumentException("未登记的实体 " + name));
    }
}
