package com.flameforge.essentialcraft5.client;

import com.flameforge.essentialcraft5.EssentialCraft5;
import com.flameforge.essentialcraft5.client.screen.MatrixTunerScreen;
import com.flameforge.essentialcraft5.registry.ECMatrixTuner;
import net.neoforged.api.distmarker.Dist;
import net.neoforged.neoforge.client.event.RegisterMenuScreensEvent;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;

@EventBusSubscriber(modid = EssentialCraft5.MODID, bus = EventBusSubscriber.Bus.MOD, value = Dist.CLIENT)
public final class MatrixTunerClient {

    private MatrixTunerClient() {
    }

    @SubscribeEvent
    public static void matrixTunerMenuScreens(RegisterMenuScreensEvent event) {
        event.register(ECMatrixTuner.MATRIX_TUNER_MENU.get(), MatrixTunerScreen::new);
    }
}
