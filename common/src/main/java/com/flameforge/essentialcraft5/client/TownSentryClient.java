package com.flameforge.essentialcraft5.client;

import com.flameforge.essentialcraft5.EssentialCraft5;
import com.flameforge.essentialcraft5.client.model.mob.SentryTurretModel;
import com.flameforge.essentialcraft5.client.model.mob.TownSentryModel;
import com.flameforge.essentialcraft5.client.render.mob.SentryTurretRenderer;
import com.flameforge.essentialcraft5.client.render.mob.TownSentryRenderer;
import com.flameforge.essentialcraft5.registry.ECTownSentry;
import net.neoforged.api.distmarker.Dist;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.client.event.EntityRenderersEvent;
import net.neoforged.bus.api.SubscribeEvent;

@EventBusSubscriber(modid = EssentialCraft5.MODID, bus = EventBusSubscriber.Bus.MOD, value = Dist.CLIENT)
public final class TownSentryClient {

    private TownSentryClient() {
    }

    @SubscribeEvent
    public static void townSentryLayerDefinitions(EntityRenderersEvent.RegisterLayerDefinitions event) {
        event.registerLayerDefinition(TownSentryModel.LAYER, TownSentryModel::createBodyLayer);
        event.registerLayerDefinition(SentryTurretModel.LAYER, SentryTurretModel::createBodyLayer);
    }

    @SubscribeEvent
    public static void townSentryRenderers(EntityRenderersEvent.RegisterRenderers event) {
        event.registerEntityRenderer(ECTownSentry.TOWN_SENTRY.get(), TownSentryRenderer::new);
        event.registerEntityRenderer(ECTownSentry.SENTRY_TURRET.get(), SentryTurretRenderer::new);
    }
}
