package com.flameforge.essentialcraft5.client.hoanna;

import com.flameforge.essentialcraft5.EssentialCraft5;
import com.flameforge.essentialcraft5.registry.ECHoanna;
import net.minecraft.server.packs.resources.ResourceManagerReloadListener;
import net.minecraftforge.api.distmarker.Dist;
import net.minecraftforge.client.event.RegisterClientReloadListenersEvent;
import net.minecraftforge.client.event.RegisterDimensionSpecialEffectsEvent;
import net.minecraftforge.client.event.RegisterGuiOverlaysEvent;
import net.minecraftforge.client.gui.overlay.VanillaGuiOverlay;
import net.minecraftforge.eventbus.api.SubscribeEvent;
import net.minecraftforge.fml.common.Mod;

@Mod.EventBusSubscriber(modid = EssentialCraft5.MODID, bus = Mod.EventBusSubscriber.Bus.MOD, value = Dist.CLIENT)
public final class HoannaClient {

    private HoannaClient() {
    }

    @SubscribeEvent
    public static void registerHoannaEffects(RegisterDimensionSpecialEffectsEvent event) {
        event.register(ECHoanna.EFFECTS, new HoannaEffects());
    }

    @SubscribeEvent
    public static void registerHoannaOverlays(RegisterGuiOverlaysEvent event) {
        event.registerAbove(VanillaGuiOverlay.FROSTBITE.id(), "hoanna_radiation", RadiationOverlay::render);
        event.registerAbove(VanillaGuiOverlay.BOSS_EVENT_PROGRESS.id(), "hoanna_event_hud", HoannaEventHud::render);
    }

    @SubscribeEvent
    public static void registerHoannaReloadListener(RegisterClientReloadListenersEvent event) {
        event.registerReloadListener((ResourceManagerReloadListener) manager -> HoannaSkyRenderer.release());
    }
}
