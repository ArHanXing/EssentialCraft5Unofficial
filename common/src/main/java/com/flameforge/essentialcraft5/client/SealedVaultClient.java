package com.flameforge.essentialcraft5.client;

import com.flameforge.essentialcraft5.EssentialCraft5;
import net.neoforged.api.distmarker.Dist;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.client.event.EntityRenderersEvent;
import net.neoforged.bus.api.SubscribeEvent;

// 要自定义粒子就在这里另加一个 RegisterParticleProvidersEvent 处理器。
@EventBusSubscriber(modid = EssentialCraft5.MODID, bus = EventBusSubscriber.Bus.MOD, value = Dist.CLIENT)
public final class SealedVaultClient {

    private SealedVaultClient() {
    }

    @SubscribeEvent
    public static void sealedVaultLayerDefinitions(EntityRenderersEvent.RegisterLayerDefinitions event) {
    }

    @SubscribeEvent
    public static void sealedVaultRenderers(EntityRenderersEvent.RegisterRenderers event) {}
}
