package com.flameforge.essentialcraft5.client;

import com.flameforge.essentialcraft5.EssentialCraft5;
import com.flameforge.essentialcraft5.client.screen.ElementalDecomposerScreen;
import com.flameforge.essentialcraft5.registry.ECDecomposer;
import net.neoforged.api.distmarker.Dist;
import net.neoforged.neoforge.client.event.RegisterMenuScreensEvent;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;

@EventBusSubscriber(modid = EssentialCraft5.MODID, bus = EventBusSubscriber.Bus.MOD, value = Dist.CLIENT)
public final class DecomposerClient {

    private DecomposerClient() {
    }

    @SubscribeEvent
    public static void decomposerMenuScreens(RegisterMenuScreensEvent event) {
        event.register(ECDecomposer.ELEMENTAL_DECOMPOSER_MENU.get(), ElementalDecomposerScreen::new);
    }
}
