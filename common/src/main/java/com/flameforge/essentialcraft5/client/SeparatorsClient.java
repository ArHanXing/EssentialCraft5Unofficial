package com.flameforge.essentialcraft5.client;

import com.flameforge.essentialcraft5.EssentialCraft5;
import com.flameforge.essentialcraft5.client.screen.AnimalSeparatorScreen;
import com.flameforge.essentialcraft5.registry.ECSeparators;
import net.neoforged.api.distmarker.Dist;
import net.neoforged.neoforge.client.event.RegisterMenuScreensEvent;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;

@EventBusSubscriber(modid = EssentialCraft5.MODID, bus = EventBusSubscriber.Bus.MOD, value = Dist.CLIENT)
public final class SeparatorsClient {

    private SeparatorsClient() {
    }

    @SubscribeEvent
    public static void separatorsMenuScreens(RegisterMenuScreensEvent event) {
        event.register(ECSeparators.ANIMAL_SEPARATOR_MENU.get(), AnimalSeparatorScreen::new);
    }
}
