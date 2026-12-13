package com.flameforge.essentialcraft5.client;

import com.flameforge.essentialcraft5.EssentialCraft5;
import com.flameforge.essentialcraft5.client.render.LeyProjectorRenderer;
import com.flameforge.essentialcraft5.client.screen.LeyProjectorScreen;
import com.flameforge.essentialcraft5.registry.ECLeyProjector;
import net.neoforged.api.distmarker.Dist;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.client.event.EntityRenderersEvent;
import net.neoforged.neoforge.client.event.RegisterMenuScreensEvent;
import net.neoforged.bus.api.SubscribeEvent;

@EventBusSubscriber(modid = EssentialCraft5.MODID, bus = EventBusSubscriber.Bus.MOD, value = Dist.CLIENT)
public final class LeyProjectorClient {

    private LeyProjectorClient() {
    }

    @SubscribeEvent
    public static void leyProjectorMenuScreens(RegisterMenuScreensEvent event) {
        event.register(ECLeyProjector.LEY_PROJECTOR_MENU.get(), LeyProjectorScreen::new);
    }

    @SubscribeEvent
    public static void leyProjectorRenderers(EntityRenderersEvent.RegisterRenderers event) {
        event.registerBlockEntityRenderer(ECLeyProjector.LEY_PROJECTOR_BE.get(), LeyProjectorRenderer::new);
    }
}
