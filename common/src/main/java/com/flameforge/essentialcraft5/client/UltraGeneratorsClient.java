package com.flameforge.essentialcraft5.client;

import com.flameforge.essentialcraft5.EssentialCraft5;
import com.flameforge.essentialcraft5.client.screen.UltraHeatGeneratorScreen;
import com.flameforge.essentialcraft5.client.screen.UltraNaturalFurnaceScreen;
import com.flameforge.essentialcraft5.registry.ECUltraGenerators;
import net.minecraft.client.gui.screens.MenuScreens;
import net.minecraftforge.api.distmarker.Dist;
import net.minecraftforge.eventbus.api.SubscribeEvent;
import net.minecraftforge.fml.common.Mod;
import net.minecraftforge.fml.event.lifecycle.FMLClientSetupEvent;

@Mod.EventBusSubscriber(modid = EssentialCraft5.MODID, bus = Mod.EventBusSubscriber.Bus.MOD, value = Dist.CLIENT)
public final class UltraGeneratorsClient {

    private UltraGeneratorsClient() {
    }

    @SubscribeEvent
    public static void ultraGeneratorsClientSetup(FMLClientSetupEvent event) {
        event.enqueueWork(() -> {
            MenuScreens.register(ECUltraGenerators.ULTRA_HEAT_GENERATOR_MENU.get(), UltraHeatGeneratorScreen::new);
            MenuScreens.register(ECUltraGenerators.ULTRA_NATURAL_FURNACE_MENU.get(), UltraNaturalFurnaceScreen::new);
        });
    }
}
