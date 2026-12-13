package com.flameforge.essentialcraft5.client;

import com.flameforge.essentialcraft5.EssentialCraft5;
import com.flameforge.essentialcraft5.client.render.MatrixCrucibleRenderer;
import com.flameforge.essentialcraft5.client.render.MatrixEchoRenderer;
import com.flameforge.essentialcraft5.client.screen.MatrixCrucibleScreen;
import com.flameforge.essentialcraft5.registry.ECMatrix;
import net.neoforged.api.distmarker.Dist;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.client.event.EntityRenderersEvent;
import net.neoforged.neoforge.client.event.RegisterMenuScreensEvent;
import net.neoforged.bus.api.SubscribeEvent;

@EventBusSubscriber(modid = EssentialCraft5.MODID, bus = EventBusSubscriber.Bus.MOD, value = Dist.CLIENT)
public final class MatrixCrucibleClient {

    private MatrixCrucibleClient() {
    }

    @SubscribeEvent
    public static void matrixCrucibleMenuScreens(RegisterMenuScreensEvent event) {
        event.register(ECMatrix.MATRIX_CRUCIBLE_MENU.get(), MatrixCrucibleScreen::new);
    }

    @SubscribeEvent
    public static void matrixCrucibleRenderers(EntityRenderersEvent.RegisterRenderers event) {
        event.registerBlockEntityRenderer(ECMatrix.MATRIX_CRUCIBLE_BE.get(), MatrixCrucibleRenderer::new);
        event.registerEntityRenderer(ECMatrix.MATRIX_ECHO.get(), MatrixEchoRenderer::new);
    }
}
