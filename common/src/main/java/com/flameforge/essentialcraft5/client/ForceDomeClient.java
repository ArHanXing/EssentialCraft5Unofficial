package com.flameforge.essentialcraft5.client;

import com.flameforge.essentialcraft5.EssentialCraft5;
import com.flameforge.essentialcraft5.client.screen.ForceDomeScreen;
import com.flameforge.essentialcraft5.registry.ECForceDome;
import net.neoforged.api.distmarker.Dist;
import net.neoforged.neoforge.client.event.RegisterMenuScreensEvent;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;

@EventBusSubscriber(modid = EssentialCraft5.MODID, bus = EventBusSubscriber.Bus.MOD, value = Dist.CLIENT)
public final class ForceDomeClient {

    private ForceDomeClient() {
    }

    @SubscribeEvent
    public static void forceDomeMenuScreens(RegisterMenuScreensEvent event) {
        event.register(ECForceDome.FORCE_DOME_MENU.get(), ForceDomeScreen::new);
    }
}
