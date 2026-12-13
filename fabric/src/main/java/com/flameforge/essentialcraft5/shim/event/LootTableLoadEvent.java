package com.flameforge.essentialcraft5.shim.event;

import com.flameforge.essentialcraft5.shim.eventbus.api.Event;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.level.storage.loot.LootPool;
import net.minecraft.world.level.storage.loot.LootTable;

import java.util.Collections;
import java.util.HashSet;
import java.util.Map;
import java.util.Set;
import java.util.WeakHashMap;

public final class LootTableLoadEvent extends Event {
    // 原版池没有名字，按池对象记，数据重载后不保留旧表。
    private static final Map<LootPool, String> NAMES = Collections.synchronizedMap(new WeakHashMap<>());

    private final ResourceLocation name;
    private final LootTable.Builder builder;
    private final Set<String> added = new HashSet<>();

    public LootTableLoadEvent(ResourceLocation name, LootTable.Builder builder) {
        this.name = name;
        this.builder = builder;
    }

    public ResourceLocation getName() {
        return name;
    }

    public void addPool(String key, LootPool pool) {
        if (added.add(key)) {
            NAMES.put(pool, key);
            builder.pool(pool);
        }
    }

    public static boolean hasPool(LootTable table, String name) {
        for (LootPool pool : table.pools) {
            if (name.equals(NAMES.get(pool))) {
                return true;
            }
        }
        return false;
    }
}
