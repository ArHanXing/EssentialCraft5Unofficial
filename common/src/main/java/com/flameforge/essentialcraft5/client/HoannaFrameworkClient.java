package com.flameforge.essentialcraft5.client;

import com.flameforge.essentialcraft5.EssentialCraft5;
import net.minecraftforge.api.distmarker.Dist;
import net.minecraftforge.client.event.EntityRenderersEvent;
import net.minecraftforge.eventbus.api.SubscribeEvent;
import net.minecraftforge.fml.common.Mod;

// 要自定义粒子就在这里另加一个 RegisterParticleProvidersEvent 处理器，方法名带 hoannaFramework 前缀，免得和别的客户端类撞名。
@Mod.EventBusSubscriber(modid = EssentialCraft5.MODID, bus = Mod.EventBusSubscriber.Bus.MOD, value = Dist.CLIENT)
public final class HoannaFrameworkClient {

    private HoannaFrameworkClient() {
    }

    @SubscribeEvent
    public static void hoannaFrameworkLayerDefinitions(EntityRenderersEvent.RegisterLayerDefinitions event) {
    }

    @SubscribeEvent
    public static void hoannaFrameworkRenderers(EntityRenderersEvent.RegisterRenderers event) {}
}
