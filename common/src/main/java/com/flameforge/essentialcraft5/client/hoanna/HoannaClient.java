package com.flameforge.essentialcraft5.client.hoanna;

import com.flameforge.essentialcraft5.EssentialCraft5;
import com.flameforge.essentialcraft5.registry.ECHoanna;
import net.minecraft.server.packs.resources.ResourceManagerReloadListener;
import net.neoforged.api.distmarker.Dist;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.client.event.RegisterClientReloadListenersEvent;
import net.neoforged.neoforge.client.event.RegisterDimensionSpecialEffectsEvent;
import net.neoforged.neoforge.client.event.RegisterGuiLayersEvent;
import net.neoforged.neoforge.client.gui.VanillaGuiLayers;
import net.neoforged.bus.api.SubscribeEvent;

@EventBusSubscriber(modid = EssentialCraft5.MODID, bus = EventBusSubscriber.Bus.MOD, value = Dist.CLIENT)
public final class HoannaClient {

    private HoannaClient() {
    }

    @SubscribeEvent
    public static void registerHoannaEffects(RegisterDimensionSpecialEffectsEvent event) {
        event.register(ECHoanna.EFFECTS, new HoannaEffects());
    }

    @SubscribeEvent
    public static void registerHoannaOverlays(RegisterGuiLayersEvent event) {
        // 同首领画面：挂在准星下面，稳在狙击镜上面
        event.registerBelow(VanillaGuiLayers.CROSSHAIR, EssentialCraft5.id("hoanna_radiation"), RadiationOverlay::render);
        event.registerAbove(VanillaGuiLayers.BOSS_OVERLAY, EssentialCraft5.id("hoanna_event_hud"), HoannaEventHud::render);
    }

    @SubscribeEvent
    public static void registerHoannaReloadListener(RegisterClientReloadListenersEvent event) {
        event.registerReloadListener((ResourceManagerReloadListener) manager -> HoannaSkyRenderer.release());
    }
}
