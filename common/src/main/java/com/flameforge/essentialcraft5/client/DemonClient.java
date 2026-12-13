package com.flameforge.essentialcraft5.client;

import com.flameforge.essentialcraft5.EssentialCraft5;
import com.flameforge.essentialcraft5.client.model.DemonModel;
import com.flameforge.essentialcraft5.client.render.DemonRenderer;
import com.flameforge.essentialcraft5.client.render.DemonicPentacleRenderer;
import com.flameforge.essentialcraft5.client.screen.DemonTradeScreen;
import com.flameforge.essentialcraft5.registry.ECDemon;
import net.neoforged.api.distmarker.Dist;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.client.event.EntityRenderersEvent;
import net.neoforged.neoforge.client.event.RegisterMenuScreensEvent;
import net.neoforged.bus.api.SubscribeEvent;

@EventBusSubscriber(modid = EssentialCraft5.MODID, bus = EventBusSubscriber.Bus.MOD, value = Dist.CLIENT)
public final class DemonClient {

    private DemonClient() {
    }

    @SubscribeEvent
    public static void demonMenuScreens(RegisterMenuScreensEvent event) {
        event.register(ECDemon.DEMON_TRADE_MENU.get(), DemonTradeScreen::new);
    }

    @SubscribeEvent
    public static void demonLayerDefinitions(EntityRenderersEvent.RegisterLayerDefinitions event) {
        event.registerLayerDefinition(DemonModel.LAYER, DemonModel::createLayer);
    }

    @SubscribeEvent
    public static void demonRenderers(EntityRenderersEvent.RegisterRenderers event) {
        event.registerEntityRenderer(ECDemon.DEMON.get(), DemonRenderer::new);
        event.registerBlockEntityRenderer(ECDemon.DEMONIC_PENTACLE_BE.get(), DemonicPentacleRenderer::new);
    }
}
