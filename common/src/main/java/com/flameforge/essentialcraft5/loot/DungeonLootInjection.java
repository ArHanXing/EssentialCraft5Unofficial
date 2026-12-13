package com.flameforge.essentialcraft5.loot;

import com.flameforge.essentialcraft5.EssentialCraft5;
import net.minecraft.core.registries.Registries;
import net.minecraft.resources.ResourceKey;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.level.storage.loot.BuiltInLootTables;
import net.minecraft.world.level.storage.loot.LootPool;
import net.minecraft.world.level.storage.loot.entries.NestedLootTable;
import net.minecraft.world.level.storage.loot.providers.number.ConstantValue;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.event.LootTableLoadEvent;
import net.neoforged.bus.api.SubscribeEvent;

import java.util.Map;

// 原作在 LootTableLoadEvent 里给地牢箱子加一个池出特殊饰品，这里照做：池只抽一次 inject/simple_dungeon 那张表，
// 几抽、权重、空条目和每件的 not_disabled 条件全写在那张表里。上古 MRU 聚集体遗迹的箱子用 chests/elder_mrucu，整张引用 simple_dungeon，所以也会出。
// 别的箱子要注入，在 INJECTIONS 里加一行「原版表 → 本模组的 inject 表」，再建对应的 JSON。
@EventBusSubscriber(modid = EssentialCraft5.MODID)
public final class DungeonLootInjection {

    public static final String POOL_NAME = "essentialcraft5:inject";
    public static final ResourceLocation SIMPLE_DUNGEON = EssentialCraft5.id("inject/simple_dungeon");

    public static final Map<ResourceLocation, ResourceLocation> INJECTIONS = Map.of(
            BuiltInLootTables.SIMPLE_DUNGEON.location(), SIMPLE_DUNGEON);

    private DungeonLootInjection() {
    }

    @SubscribeEvent
    public static void onLootTableLoad(LootTableLoadEvent event) {
        ResourceLocation inject = INJECTIONS.get(event.getName());
        if (inject == null || event.getTable().getPool(POOL_NAME) != null) {
            return;
        }
        event.getTable().addPool(LootPool.lootPool()
                .name(POOL_NAME)
                .setRolls(ConstantValue.exactly(1F))
                .add(NestedLootTable.lootTableReference(ResourceKey.create(Registries.LOOT_TABLE, inject)))
                .build());
    }
}
