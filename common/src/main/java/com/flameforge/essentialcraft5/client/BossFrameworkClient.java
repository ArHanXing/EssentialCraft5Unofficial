package com.flameforge.essentialcraft5.client;

import com.flameforge.essentialcraft5.EssentialCraft5;
import com.flameforge.essentialcraft5.client.boss.BossFxClient;
import com.flameforge.essentialcraft5.client.boss.CalamityHeartOverlay;
import net.minecraftforge.api.distmarker.Dist;
import net.minecraftforge.client.event.EntityRenderersEvent;
import net.minecraftforge.client.event.RegisterGuiOverlaysEvent;
import net.minecraftforge.client.gui.overlay.VanillaGuiOverlay;
import net.minecraftforge.eventbus.api.SubscribeEvent;
import net.minecraftforge.fml.common.Mod;

// 首领整屏画面登记在霜冻层之上，和辐射晕影同一层：暗角、南瓜头、霜冻在下，准星、快捷栏在上。
// 模型层、渲染器的处理器故意空着，用框架的首领在自己的客户端类里登记。
@Mod.EventBusSubscriber(modid = EssentialCraft5.MODID, bus = Mod.EventBusSubscriber.Bus.MOD, value = Dist.CLIENT)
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
    public static void bossFrameworkOverlays(RegisterGuiOverlaysEvent event) {
        event.registerAbove(VanillaGuiOverlay.FROSTBITE.id(), "boss_fx", BossFxClient::render);
        // 天灾之心的名字大字、横幅：压在所有原版层上面（同标题字幕）
        event.registerAboveAll("calamity_heart_title", CalamityHeartOverlay::render);
    }
}
