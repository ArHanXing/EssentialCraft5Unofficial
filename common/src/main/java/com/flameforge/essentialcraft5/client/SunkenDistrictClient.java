package com.flameforge.essentialcraft5.client;

import com.flameforge.essentialcraft5.EssentialCraft5;
import com.flameforge.essentialcraft5.client.model.mob.AbyssTyrantModel;
import com.flameforge.essentialcraft5.client.model.mob.AbyssalEelModel;
import com.flameforge.essentialcraft5.client.render.mob.ECMobRenderer;
import com.flameforge.essentialcraft5.registry.ECSunkenDistrict;
import net.minecraftforge.api.distmarker.Dist;
import net.minecraftforge.client.event.EntityRenderersEvent;
import net.minecraftforge.eventbus.api.SubscribeEvent;
import net.minecraftforge.fml.common.Mod;

@Mod.EventBusSubscriber(modid = EssentialCraft5.MODID, bus = Mod.EventBusSubscriber.Bus.MOD, value = Dist.CLIENT)
public final class SunkenDistrictClient {

    private SunkenDistrictClient() {
    }

    @SubscribeEvent
    public static void sunkenDistrictLayerDefinitions(EntityRenderersEvent.RegisterLayerDefinitions event) {
        event.registerLayerDefinition(AbyssTyrantModel.LAYER, AbyssalEelModel::createLayer);
    }

    @SubscribeEvent
    public static void sunkenDistrictRenderers(EntityRenderersEvent.RegisterRenderers event) {
        event.registerEntityRenderer(ECSunkenDistrict.ABYSS_TYRANT.get(),
                ctx -> new ECMobRenderer<>(ctx, new AbyssTyrantModel(ctx.bakeLayer(AbyssTyrantModel.LAYER)), 0.4F, "abyss_tyrant")
                        .withGlow().withScale(AbyssTyrantModel.SCALE));
    }
}
