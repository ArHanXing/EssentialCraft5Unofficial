package com.flameforge.essentialcraft5.client;

import com.flameforge.essentialcraft5.EssentialCraft5;
import com.flameforge.essentialcraft5.client.model.mob.AbyssalEelModel;
import com.flameforge.essentialcraft5.client.model.mob.ChaosAberrantModel;
import com.flameforge.essentialcraft5.client.model.mob.ChaosLarvaModel;
import com.flameforge.essentialcraft5.client.model.mob.EmberSpiritModel;
import com.flameforge.essentialcraft5.client.render.mob.ECMobRenderer;
import com.flameforge.essentialcraft5.client.render.mob.EmberSpiritRenderer;
import com.flameforge.essentialcraft5.registry.ECHoannaNativesB;
import net.minecraft.client.renderer.entity.NoopRenderer;
import net.neoforged.api.distmarker.Dist;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.client.event.EntityRenderersEvent;
import net.neoforged.bus.api.SubscribeEvent;

@EventBusSubscriber(modid = EssentialCraft5.MODID, bus = EventBusSubscriber.Bus.MOD, value = Dist.CLIENT)
public final class HoannaNativesBClient {

    private HoannaNativesBClient() {
    }

    @SubscribeEvent
    public static void hoannaNativesBLayerDefinitions(EntityRenderersEvent.RegisterLayerDefinitions event) {
        event.registerLayerDefinition(ChaosAberrantModel.LAYER, ChaosAberrantModel::createLayer);
        event.registerLayerDefinition(ChaosLarvaModel.LAYER, ChaosLarvaModel::createLayer);
        event.registerLayerDefinition(EmberSpiritModel.LAYER, EmberSpiritModel::createLayer);
        event.registerLayerDefinition(AbyssalEelModel.LAYER, AbyssalEelModel::createLayer);
    }

    @SubscribeEvent
    public static void hoannaNativesBRenderers(EntityRenderersEvent.RegisterRenderers event) {
        event.registerEntityRenderer(ECHoannaNativesB.CHAOS_ABERRANT.get(),
                ctx -> new ECMobRenderer<>(ctx, new ChaosAberrantModel(ctx.bakeLayer(ChaosAberrantModel.LAYER)), 0.8F, "chaos_aberrant")
                        .withGlow().withElite());
        event.registerEntityRenderer(ECHoannaNativesB.CHAOS_LARVA.get(),
                ctx -> new ECMobRenderer<>(ctx, new ChaosLarvaModel(ctx.bakeLayer(ChaosLarvaModel.LAYER)), 0.25F, "chaos_aberrant").withGlow());
        event.registerEntityRenderer(ECHoannaNativesB.EMBER_SPIRIT.get(), EmberSpiritRenderer::new);
        event.registerEntityRenderer(ECHoannaNativesB.EMBER_SPIRIT_BOLT.get(), NoopRenderer::new);
        event.registerEntityRenderer(ECHoannaNativesB.ABYSSAL_EEL.get(),
                ctx -> new ECMobRenderer<>(ctx, new AbyssalEelModel(ctx.bakeLayer(AbyssalEelModel.LAYER)), 0.4F, "abyssal_eel")
                        .withGlow().withElite());
    }
}
