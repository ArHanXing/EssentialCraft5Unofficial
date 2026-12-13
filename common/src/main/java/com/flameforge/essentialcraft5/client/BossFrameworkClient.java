package com.flameforge.essentialcraft5.client;

import com.flameforge.essentialcraft5.EssentialCraft5;
import com.flameforge.essentialcraft5.client.boss.BossFxClient;
import com.flameforge.essentialcraft5.client.boss.CalamityHeartOverlay;
import net.neoforged.api.distmarker.Dist;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.client.event.EntityRenderersEvent;
import net.neoforged.neoforge.client.event.RegisterGuiLayersEvent;
import net.neoforged.neoforge.client.gui.VanillaGuiLayers;
import net.neoforged.bus.api.SubscribeEvent;

// 模型层、渲染器两个处理器故意留空：框架本身没有实体，用框架的首领在自己的客户端类里登记。
@EventBusSubscriber(modid = EssentialCraft5.MODID, bus = EventBusSubscriber.Bus.MOD, value = Dist.CLIENT)
public final class BossFrameworkClient {

    private BossFrameworkClient() {
    }

    @SubscribeEvent
    public static void bossFrameworkLayerDefinitions(EntityRenderersEvent.RegisterLayerDefinitions event) {
    }

    @SubscribeEvent
    public static void bossFrameworkRenderers(EntityRenderersEvent.RegisterRenderers event) {
    }

    @SubscribeEvent
    public static void bossFrameworkOverlays(RegisterGuiLayersEvent event) {
        // 挂在准星下面而不是镜头覆盖层上面：狙击镜也挂在镜头覆盖层上面，同一个锚点上后登记的反而在下面，会被镜盖住（1.20.1 是镜在下）
        event.registerBelow(VanillaGuiLayers.CROSSHAIR, EssentialCraft5.id("boss_fx"), BossFxClient::render);
        // 天灾之心的名字大字、横幅：压在所有原版层上面（同标题字幕）
        event.registerAboveAll(EssentialCraft5.id("calamity_heart_title"), CalamityHeartOverlay::render);
    }
}
