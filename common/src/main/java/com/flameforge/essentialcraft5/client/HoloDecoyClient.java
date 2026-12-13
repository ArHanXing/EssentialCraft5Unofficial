package com.flameforge.essentialcraft5.client;

import com.flameforge.essentialcraft5.EssentialCraft5;
import com.flameforge.essentialcraft5.client.render.HoloDecoyRenderer;
import com.flameforge.essentialcraft5.registry.ECHoloDecoy;
import net.neoforged.api.distmarker.Dist;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.client.event.EntityRenderersEvent;
import net.neoforged.bus.api.SubscribeEvent;

@EventBusSubscriber(modid = EssentialCraft5.MODID, bus = EventBusSubscriber.Bus.MOD, value = Dist.CLIENT)
public final class HoloDecoyClient {

    private HoloDecoyClient() {
    }

    @SubscribeEvent
    public static void holoDecoyRenderers(EntityRenderersEvent.RegisterRenderers event) {
        event.registerEntityRenderer(ECHoloDecoy.HOLO_DECOY.get(), HoloDecoyRenderer::new);
    }
}
