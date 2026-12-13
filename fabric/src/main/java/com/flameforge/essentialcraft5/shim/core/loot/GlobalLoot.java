package com.flameforge.essentialcraft5.shim.core.loot;

import com.flameforge.essentialcraft5.shim.common.loot.IGlobalLootModifier;
import com.flameforge.essentialcraft5.shim.registries.ForgeRegistries;
import com.flameforge.essentialcraft5.shim.registries.RegisterEvent;
import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import com.mojang.serialization.JsonOps;
import it.unimi.dsi.fastutil.objects.ObjectArrayList;
import net.fabricmc.fabric.api.loot.v2.LootTableEvents;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.packs.resources.Resource;
import net.minecraft.server.packs.resources.ResourceManager;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.storage.loot.LootContext;
import net.minecraft.world.level.storage.loot.LootDataType;
import net.minecraft.world.level.storage.loot.LootTable;

import java.io.IOException;
import java.io.UncheckedIOException;
import java.util.ArrayList;
import java.util.IdentityHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.function.Consumer;

public final class GlobalLoot {
    private record State(Map<LootTable, ResourceLocation> ids, List<IGlobalLootModifier> modifiers) {
    }

    public interface Identified {
        ResourceLocation ec5$id();

        void ec5$id(ResourceLocation id);
    }

    public static void identify(LootTable table, ResourceLocation id) {
        ((Identified) table).ec5$id(id);
    }

    private static final ThreadLocal<ResourceLocation> CURRENT = new ThreadLocal<>();
    private static volatile State state = new State(Map.of(), List.of());

    private GlobalLoot() {
    }

    public static ResourceLocation currentTable() {
        return CURRENT.get();
    }

    public static void register() {
        LootTableEvents.ALL_LOADED.register((resources, tables) -> {
            Map<LootTable, ResourceLocation> ids = new IdentityHashMap<>();
            for (ResourceLocation key : tables.getKeys(LootDataType.TABLE)) {
                LootTable table = tables.getLootTable(key);
                if (table != LootTable.EMPTY) {
                    ids.put(table, key);
                }
            }
            state = new State(ids, load(resources));
        });
    }

    private static JsonObject read(Resource resource) {
        try (var reader = resource.openAsReader()) {
            return JsonParser.parseReader(reader).getAsJsonObject();
        } catch (IOException e) {
            throw new UncheckedIOException(e);
        }
    }

    private static List<IGlobalLootModifier> load(ResourceManager resources) {
        ResourceLocation manifest = new ResourceLocation("forge", "loot_modifiers/global_loot_modifiers.json");
        var entries = new LinkedHashSet<ResourceLocation>();
        for (Resource resource : resources.getResourceStack(manifest)) {
            JsonObject json = read(resource);
            if (json.has("replace") && json.get("replace").getAsBoolean()) {
                entries.clear();
            }
            for (JsonElement item : json.getAsJsonArray("entries")) {
                ResourceLocation id = new ResourceLocation(item.getAsString());
                if ("essentialcraft5".equals(id.getNamespace())) {
                    entries.remove(id);
                    entries.add(id);
                }
            }
        }
        var modifiers = new ArrayList<IGlobalLootModifier>();
        for (ResourceLocation id : entries) {
            var file = new ResourceLocation(id.getNamespace(), "loot_modifiers/" + id.getPath() + ".json");
            JsonObject json = read(resources.getResource(file).orElseThrow());
            ResourceLocation type = new ResourceLocation(json.get("type").getAsString());
            var codec = RegisterEvent.local(ForgeRegistries.Keys.GLOBAL_LOOT_MODIFIER_SERIALIZERS, type);
            if (codec == null) {
                throw new IllegalArgumentException("找不到战利品修改器 " + type);
            }
            var parsed = codec.parse(JsonOps.INSTANCE, json);
            modifiers.add((IGlobalLootModifier) parsed.result().orElseThrow(() ->
                    new IllegalArgumentException("无效的战利品修改器 " + file + " " + parsed.error())));
        }
        return List.copyOf(modifiers);
    }

    public static void generate(LootTable table, LootContext context, Consumer<ItemStack> output,
                                Consumer<Consumer<ItemStack>> generate) {
        State current = state;
        if (current.modifiers().isEmpty()) {
            generate.accept(output);
            return;
        }
        var items = new ObjectArrayList<ItemStack>();
        generate.accept(items::add);
        ResourceLocation parent = CURRENT.get();
        ResourceLocation id = ((Identified) table).ec5$id();
        CURRENT.set(id == null ? current.ids().get(table) : id);
        try {
            for (IGlobalLootModifier modifier : current.modifiers()) {
                items = modifier.apply(items, context);
            }
        } finally {
            if (parent == null) {
                CURRENT.remove();
            } else {
                CURRENT.set(parent);
            }
        }
        items.forEach(output);
    }
}
