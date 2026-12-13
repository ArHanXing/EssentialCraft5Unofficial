package com.flameforge.essentialcraft5.client;

import com.flameforge.essentialcraft5.EssentialCraft5;
import com.flameforge.essentialcraft5.client.screen.UltraHeatGeneratorScreen;
import com.flameforge.essentialcraft5.client.screen.UltraNaturalFurnaceScreen;
import com.flameforge.essentialcraft5.registry.ECUltraGenerators;
import net.neoforged.api.distmarker.Dist;
import net.neoforged.neoforge.client.event.RegisterMenuScreensEvent;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;

@EventBusSubscriber(modid = EssentialCraft5.MODID, bus = EventBusSubscriber.Bus.MOD, value = Dist.CLIENT)
public final class UltraGeneratorsClient {

    private UltraGeneratorsClient() {
    }

    @SubscribeEvent
    public static void ultraGeneratorsMenuScreens(RegisterMenuScreensEvent event) {
        event.register(ECUltraGenerators.ULTRA_HEAT_GENERATOR_MENU.get(), UltraHeatGeneratorScreen::new);
        event.register(ECUltraGenerators.ULTRA_NATURAL_FURNACE_MENU.get(), UltraNaturalFurnaceScreen::new);
    }
}
