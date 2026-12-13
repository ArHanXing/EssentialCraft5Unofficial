package com.flameforge.essentialcraft5.client;

import com.flameforge.essentialcraft5.EssentialCraft5;
import com.flameforge.essentialcraft5.client.render.LeyCondenserRenderer;
import com.flameforge.essentialcraft5.client.screen.LeyCondenserScreen;
import com.flameforge.essentialcraft5.registry.ECLeyCondenser;
import net.neoforged.api.distmarker.Dist;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.client.event.EntityRenderersEvent;
import net.neoforged.neoforge.client.event.RegisterMenuScreensEvent;
import net.neoforged.bus.api.SubscribeEvent;

@EventBusSubscriber(modid = EssentialCraft5.MODID, bus = EventBusSubscriber.Bus.MOD, value = Dist.CLIENT)
public final class LeyCondenserClient {

    private LeyCondenserClient() {
    }

    @SubscribeEvent
    public static void leyCondenserMenuScreens(RegisterMenuScreensEvent event) {
        event.register(ECLeyCondenser.LEY_CONDENSER_MENU.get(), LeyCondenserScreen::new);
    }

    @SubscribeEvent
    public static void leyCondenserRenderers(EntityRenderersEvent.RegisterRenderers event) {
        event.registerBlockEntityRenderer(ECLeyCondenser.LEY_CONDENSER_BE.get(), LeyCondenserRenderer::new);
    }
}
