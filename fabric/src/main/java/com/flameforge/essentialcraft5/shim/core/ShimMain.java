package com.flameforge.essentialcraft5.shim.core;

import com.flameforge.essentialcraft5.shim.api.distmarker.Dist;
import com.flameforge.essentialcraft5.shim.common.capabilities.RegisterCapabilitiesEvent;
import com.flameforge.essentialcraft5.shim.core.damage.DamageHooks;
import com.flameforge.essentialcraft5.shim.core.transfer.TransferEndpoints;
import com.flameforge.essentialcraft5.shim.core.trinkets.TrinketBridge;
import com.flameforge.essentialcraft5.shim.core.wire.EntityEvents;
import com.flameforge.essentialcraft5.shim.core.wire.PlayerEvents;
import com.flameforge.essentialcraft5.shim.core.wire.PlayerPersistence;
import com.flameforge.essentialcraft5.shim.core.wire.ProtectionChecks;
import com.flameforge.essentialcraft5.shim.core.wire.ServerEvents;
import com.flameforge.essentialcraft5.shim.core.loot.GlobalLoot;
import com.flameforge.essentialcraft5.shim.core.recipe.TaggedCrafting;
import com.flameforge.essentialcraft5.shim.core.worldgen.BiomeChanges;
import com.flameforge.essentialcraft5.shim.fml.event.config.ModConfigEvent;
import com.flameforge.essentialcraft5.shim.fml.event.lifecycle.FMLCommonSetupEvent;
import com.flameforge.essentialcraft5.shim.fml.event.lifecycle.FMLLoadCompleteEvent;
import com.flameforge.essentialcraft5.shim.fml.loading.FMLEnvironment;
import com.flameforge.essentialcraft5.shim.gametest.GameTestHolder;
import com.flameforge.essentialcraft5.shim.gametest.ShimGameTests;
import com.flameforge.essentialcraft5.shim.network.NetworkRegistry;
import com.flameforge.essentialcraft5.shim.registries.RegisterEvent;
import net.fabricmc.api.ModInitializer;

public final class ShimMain implements ModInitializer {
    @Override
    public void onInitialize() {
        ModConfigEvent.register();
        ProtectionChecks.register();
        ShimLoading.construct();
        RegisterEvent.fireAll(ShimLoading.MOD_BUS);
        TaggedCrafting.register();
        TrinketBridge.register();
        ShimLoading.MOD_BUS.post(new RegisterCapabilitiesEvent());
        EntityEvents.registerTypes();
        BiomeChanges.register();
        GlobalLoot.register();
        TransferEndpoints.register();
        ServerEvents.register();
        EntityEvents.register();
        DamageHooks.register();
        PlayerPersistence.register();
        PlayerEvents.register();
        ShimLoading.MOD_BUS.post(new FMLCommonSetupEvent());
        NetworkRegistry.start();
        if (FMLEnvironment.dist == Dist.DEDICATED_SERVER) {
            ShimLoading.MOD_BUS.post(new FMLLoadCompleteEvent());
        }
        if (System.getProperty("fabric-api.gametest") != null) {
            ShimGameTests.register(ShimLoading.scan().annotatedWith(GameTestHolder.class));
        }
    }
}
