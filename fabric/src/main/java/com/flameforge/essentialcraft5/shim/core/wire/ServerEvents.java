package com.flameforge.essentialcraft5.shim.core.wire;

import com.flameforge.essentialcraft5.shim.event.AddReloadListenerEvent;
import com.flameforge.essentialcraft5.shim.event.BuildCreativeModeTabContentsEvent;
import com.flameforge.essentialcraft5.shim.event.LootTableLoadEvent;
import com.flameforge.essentialcraft5.shim.event.RegisterCommandsEvent;
import com.flameforge.essentialcraft5.shim.event.TagsUpdatedEvent;
import com.flameforge.essentialcraft5.shim.event.TickEvent;
import com.flameforge.essentialcraft5.shim.server.ServerLifecycleHooks;
import net.fabricmc.fabric.api.command.v2.CommandRegistrationCallback;
import net.fabricmc.fabric.api.event.lifecycle.v1.CommonLifecycleEvents;
import net.fabricmc.fabric.api.event.lifecycle.v1.ServerTickEvents;
import net.fabricmc.fabric.api.itemgroup.v1.ItemGroupEvents;
import net.fabricmc.fabric.api.loot.v2.LootTableEvents;
import net.minecraft.world.item.CreativeModeTabs;

import static com.flameforge.essentialcraft5.shim.core.ShimLoading.GAME_BUS;
import static com.flameforge.essentialcraft5.shim.core.ShimLoading.MOD_BUS;
import static com.flameforge.essentialcraft5.shim.event.TickEvent.Phase.END;
import static com.flameforge.essentialcraft5.shim.event.TickEvent.Phase.START;

public final class ServerEvents {
    private ServerEvents() {
    }

    public static void register() {
        ServerLifecycleHooks.register();
        ServerTickEvents.START_SERVER_TICK.register(server -> GAME_BUS.post(new TickEvent.ServerTickEvent(START, server)));
        ServerTickEvents.END_SERVER_TICK.register(server -> GAME_BUS.post(new TickEvent.ServerTickEvent(END, server)));
        ServerTickEvents.START_WORLD_TICK.register(level -> GAME_BUS.post(new TickEvent.LevelTickEvent(START, level)));
        ServerTickEvents.END_WORLD_TICK.register(level -> GAME_BUS.post(new TickEvent.LevelTickEvent(END, level)));
        CommandRegistrationCallback.EVENT.register((dispatcher, context, mode) ->
                GAME_BUS.post(new RegisterCommandsEvent(dispatcher, context)));
        CommonLifecycleEvents.TAGS_LOADED.register((registries, client) ->
                GAME_BUS.post(new TagsUpdatedEvent(registries, client, false)));
        GAME_BUS.post(new AddReloadListenerEvent());
        LootTableEvents.MODIFY.register((resources, data, id, builder, source) -> {
            if (source.isBuiltin()) {
                GAME_BUS.post(new LootTableLoadEvent(id, builder));
            }
        });
        ItemGroupEvents.modifyEntriesEvent(CreativeModeTabs.SPAWN_EGGS).register(output ->
                MOD_BUS.post(new BuildCreativeModeTabContentsEvent(CreativeModeTabs.SPAWN_EGGS, output)));
    }
}
