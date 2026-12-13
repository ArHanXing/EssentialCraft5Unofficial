package com.flameforge.essentialcraft5.client;

import com.flameforge.essentialcraft5.EssentialCraft5;
import com.flameforge.essentialcraft5.client.render.RadiatingChamberRenderer;
import com.flameforge.essentialcraft5.client.screen.RadiatingChamberScreen;
import com.flameforge.essentialcraft5.registry.ECRadiatingChamber;
import net.neoforged.api.distmarker.Dist;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.client.event.EntityRenderersEvent;
import net.neoforged.neoforge.client.event.RegisterMenuScreensEvent;
import net.neoforged.bus.api.SubscribeEvent;

@EventBusSubscriber(modid = EssentialCraft5.MODID, bus = EventBusSubscriber.Bus.MOD, value = Dist.CLIENT)
public final class RadiatingChamberClient {

    private RadiatingChamberClient() {
    }

    @SubscribeEvent
    public static void radiatingChamberMenuScreens(RegisterMenuScreensEvent event) {
        event.register(ECRadiatingChamber.RADIATING_CHAMBER_MENU.get(), RadiatingChamberScreen::new);
    }

    @SubscribeEvent
    public static void registerRenderers(EntityRenderersEvent.RegisterRenderers event) {
        event.registerBlockEntityRenderer(ECRadiatingChamber.RADIATING_CHAMBER_BE.get(), RadiatingChamberRenderer::new);
    }
}
