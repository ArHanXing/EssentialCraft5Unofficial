package com.flameforge.essentialcraft5.client;

import com.flameforge.essentialcraft5.EssentialCraft5;
import com.flameforge.essentialcraft5.client.hoanna.LeyStarfallRenderer;
import com.flameforge.essentialcraft5.registry.ECHoannaStorm;
import net.minecraftforge.api.distmarker.Dist;
import net.minecraftforge.client.event.EntityRenderersEvent;
import net.minecraftforge.eventbus.api.SubscribeEvent;
import net.minecraftforge.fml.common.Mod;

// 风暴的天色、光幕、光点和辐射热点的细尘在 client/hoanna 的游戏总线类里画，用原版粒子，不注册新粒子
@Mod.EventBusSubscriber(modid = EssentialCraft5.MODID, bus = Mod.EventBusSubscriber.Bus.MOD, value = Dist.CLIENT)
public final class HoannaStormClient {

    private HoannaStormClient() {
    }

    @SubscribeEvent
    public static void hoannaStormLayerDefinitions(EntityRenderersEvent.RegisterLayerDefinitions event) {
    }

    @SubscribeEvent
    public static void hoannaStormRenderers(EntityRenderersEvent.RegisterRenderers event) {
        event.registerEntityRenderer(ECHoannaStorm.LEY_STARFALL.get(), LeyStarfallRenderer::new);
    }
}
