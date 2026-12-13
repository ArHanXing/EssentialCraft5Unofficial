package com.flameforge.essentialcraft5.client;

import com.flameforge.essentialcraft5.EssentialCraft5;
import com.flameforge.essentialcraft5.client.screen.DimensionalTransceiverScreen;
import com.flameforge.essentialcraft5.client.screen.MagicalFurnaceScreen;
import com.flameforge.essentialcraft5.client.screen.MagicalTeleporterScreen;
import com.flameforge.essentialcraft5.registry.ECVoidMachines;
import net.neoforged.api.distmarker.Dist;
import net.neoforged.neoforge.client.event.RegisterMenuScreensEvent;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;

@EventBusSubscriber(modid = EssentialCraft5.MODID, bus = EventBusSubscriber.Bus.MOD, value = Dist.CLIENT)
public final class VoidMachinesClient {

    private VoidMachinesClient() {
    }

    @SubscribeEvent
    public static void voidMachinesMenuScreens(RegisterMenuScreensEvent event) {
        event.register(ECVoidMachines.MAGICAL_TELEPORTER_MENU.get(), MagicalTeleporterScreen::new);
        event.register(ECVoidMachines.MAGICAL_FURNACE_MENU.get(), MagicalFurnaceScreen::new);
        event.register(ECVoidMachines.DIMENSIONAL_TRANSCEIVER_MENU.get(), DimensionalTransceiverScreen::new);
    }
}
