package com.flameforge.essentialcraft5.client;

import com.flameforge.essentialcraft5.EssentialCraft5;
import com.flameforge.essentialcraft5.client.render.SolarPrismRenderer;
import com.flameforge.essentialcraft5.client.screen.EnderGeneratorScreen;
import com.flameforge.essentialcraft5.client.screen.SunRayAbsorberScreen;
import com.flameforge.essentialcraft5.registry.ECSolar;
import net.neoforged.api.distmarker.Dist;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.client.event.EntityRenderersEvent;
import net.neoforged.neoforge.client.event.RegisterMenuScreensEvent;
import net.neoforged.bus.api.SubscribeEvent;

@EventBusSubscriber(modid = EssentialCraft5.MODID, bus = EventBusSubscriber.Bus.MOD, value = Dist.CLIENT)
public final class SolarClient {

    private SolarClient() {
    }

    @SubscribeEvent
    public static void solarMenuScreens(RegisterMenuScreensEvent event) {
        event.register(ECSolar.SUN_RAY_ABSORBER_MENU.get(), SunRayAbsorberScreen::new);
        event.register(ECSolar.ENDER_GENERATOR_MENU.get(), EnderGeneratorScreen::new);
    }

    @SubscribeEvent
    public static void registerRenderers(EntityRenderersEvent.RegisterRenderers event) {
        event.registerBlockEntityRenderer(ECSolar.SOLAR_PRISM_BE.get(), SolarPrismRenderer::new);
    }
}
