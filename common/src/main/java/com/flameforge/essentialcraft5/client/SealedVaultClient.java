package com.flameforge.essentialcraft5.client;

import com.flameforge.essentialcraft5.EssentialCraft5;
import net.minecraftforge.api.distmarker.Dist;
import net.minecraftforge.client.event.EntityRenderersEvent;
import net.minecraftforge.eventbus.api.SubscribeEvent;
import net.minecraftforge.fml.common.Mod;

// 要自定义粒子就在这里另加 RegisterParticleProvidersEvent 处理器，方法名带 sealedVault 前缀，免得和别的客户端类撞名
@Mod.EventBusSubscriber(modid = EssentialCraft5.MODID, bus = Mod.EventBusSubscriber.Bus.MOD, value = Dist.CLIENT)
public final class SealedVaultClient {

    private SealedVaultClient() {
    }

    @SubscribeEvent
    public static void sealedVaultLayerDefinitions(EntityRenderersEvent.RegisterLayerDefinitions event) {
    }

    @SubscribeEvent
    public static void sealedVaultRenderers(EntityRenderersEvent.RegisterRenderers event) {}
}
