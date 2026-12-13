package com.flameforge.essentialcraft5.client;

import com.flameforge.essentialcraft5.EssentialCraft5;
import com.flameforge.essentialcraft5.client.screen.EnrichmentAcceptorScreen;
import com.flameforge.essentialcraft5.client.screen.EnrichmentStateCheckerScreen;
import com.flameforge.essentialcraft5.client.screen.IntersectorScreen;
import com.flameforge.essentialcraft5.registry.ECEnrichment;
import net.neoforged.api.distmarker.Dist;
import net.neoforged.neoforge.client.event.RegisterMenuScreensEvent;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;

// 原作接收器的 TESR（RenderMRULink）是空的，不移植；汇流器的渲染层写在模型 JSON 里
@EventBusSubscriber(modid = EssentialCraft5.MODID, bus = EventBusSubscriber.Bus.MOD, value = Dist.CLIENT)
public final class EnrichmentClient {

    private EnrichmentClient() {
    }

    @SubscribeEvent
    public static void enrichmentMenuScreens(RegisterMenuScreensEvent event) {
        event.register(ECEnrichment.EC_ACCEPTOR_MENU.get(), EnrichmentAcceptorScreen::new);
        event.register(ECEnrichment.EC_STATE_CHECKER_MENU.get(), EnrichmentStateCheckerScreen::new);
        event.register(ECEnrichment.INTERSECTOR_MENU.get(), IntersectorScreen::new);
    }
}
