package com.flameforge.essentialcraft5.client;

import com.flameforge.essentialcraft5.EssentialCraft5;
import com.flameforge.essentialcraft5.client.render.MRUArrowRenderer;
import com.flameforge.essentialcraft5.client.render.WindMageRenderer;
import com.flameforge.essentialcraft5.registry.ECWindMage;
import net.neoforged.api.distmarker.Dist;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.client.event.EntityRenderersEvent;
import net.neoforged.bus.api.SubscribeEvent;

@EventBusSubscriber(modid = EssentialCraft5.MODID, bus = EventBusSubscriber.Bus.MOD, value = Dist.CLIENT)
public final class WindMageClient {

    private WindMageClient() {
    }

    @SubscribeEvent
    public static void registerLayerDefinitions(EntityRenderersEvent.RegisterLayerDefinitions event) {
        event.registerLayerDefinition(WindMageRenderer.LAYER, WindMageRenderer::createLayer);
    }

    @SubscribeEvent
    public static void registerRenderers(EntityRenderersEvent.RegisterRenderers event) {
        event.registerEntityRenderer(ECWindMage.WIND_MAGE.get(), WindMageRenderer::new);
        event.registerEntityRenderer(ECWindMage.MRU_ARROW.get(), MRUArrowRenderer::new);
    }
}
