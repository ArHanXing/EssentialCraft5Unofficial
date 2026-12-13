package com.flameforge.essentialcraft5.shim.core.wire;

import com.flameforge.essentialcraft5.shim.event.AddReloadListenerEvent;
import com.flameforge.essentialcraft5.shim.event.BuildCreativeModeTabContentsEvent;
import com.flameforge.essentialcraft5.shim.event.LootTableLoadEvent;
import com.flameforge.essentialcraft5.shim.event.RegisterCommandsEvent;
import com.flameforge.essentialcraft5.shim.event.TagsUpdatedEvent;
import com.flameforge.essentialcraft5.shim.event.tick.LevelTickEvent;
import com.flameforge.essentialcraft5.shim.event.tick.ServerTickEvent;
import com.flameforge.essentialcraft5.shim.server.ServerLifecycleHooks;
import net.fabricmc.fabric.api.command.v2.CommandRegistrationCallback;
import net.fabricmc.fabric.api.event.lifecycle.v1.CommonLifecycleEvents;
import net.fabricmc.fabric.api.event.lifecycle.v1.ServerTickEvents;
import net.fabricmc.fabric.api.itemgroup.v1.ItemGroupEvents;
import net.fabricmc.fabric.api.loot.v3.LootTableEvents;
import net.minecraft.world.item.CreativeModeTabs;

import static com.flameforge.essentialcraft5.shim.core.ShimLoading.GAME_BUS;
import static com.flameforge.essentialcraft5.shim.core.ShimLoading.MOD_BUS;

public final class ServerEvents {
    private ServerEvents() {
    }

    public static void register() {
        ServerLifecycleHooks.register();
        ServerTickEvents.START_SERVER_TICK.register(server -> GAME_BUS.post(new ServerTickEvent.Pre(server)));
        ServerTickEvents.END_SERVER_TICK.register(server -> GAME_BUS.post(new ServerTickEvent.Post(server)));
        ServerTickEvents.START_WORLD_TICK.register(level -> GAME_BUS.post(new LevelTickEvent.Pre(level)));
        ServerTickEvents.END_WORLD_TICK.register(level -> GAME_BUS.post(new LevelTickEvent.Post(level)));
        CommandRegistrationCallback.EVENT.register((dispatcher, context, mode) ->
                GAME_BUS.post(new RegisterCommandsEvent(dispatcher, context)));
        CommonLifecycleEvents.TAGS_LOADED.register((registries, client) ->
                GAME_BUS.post(new TagsUpdatedEvent(registries, client, false)));
        GAME_BUS.post(new AddReloadListenerEvent());
        LootTableEvents.MODIFY.register((key, builder, source, registries) -> {
            if (source.isBuiltin()) {
                GAME_BUS.post(new LootTableLoadEvent(key.location(), builder));
            }
        });
        ItemGroupEvents.modifyEntriesEvent(CreativeModeTabs.SPAWN_EGGS).register(output ->
                MOD_BUS.post(new BuildCreativeModeTabContentsEvent(CreativeModeTabs.SPAWN_EGGS, output)));
    }
}
