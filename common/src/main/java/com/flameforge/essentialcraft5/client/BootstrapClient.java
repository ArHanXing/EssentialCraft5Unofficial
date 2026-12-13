package com.flameforge.essentialcraft5.client;

import com.flameforge.essentialcraft5.EssentialCraft5;
import com.flameforge.essentialcraft5.client.render.MatrixAbsorberRenderer;
import com.flameforge.essentialcraft5.client.screen.MatrixAbsorberScreen;
import com.flameforge.essentialcraft5.registry.ECBootstrap;
import net.minecraft.client.Minecraft;
import net.minecraft.world.entity.player.Player;
import net.neoforged.api.distmarker.Dist;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.client.event.EntityRenderersEvent;
import net.neoforged.neoforge.client.event.RegisterMenuScreensEvent;
import net.neoforged.bus.api.SubscribeEvent;
import org.jetbrains.annotations.Nullable;

@EventBusSubscriber(modid = EssentialCraft5.MODID, bus = EventBusSubscriber.Bus.MOD, value = Dist.CLIENT)
public final class BootstrapClient {

    private BootstrapClient() {
    }

    @SubscribeEvent
    public static void bootstrapMenuScreens(RegisterMenuScreensEvent event) {
        event.register(ECBootstrap.MATRIX_ABSORBER_MENU.get(), MatrixAbsorberScreen::new);
    }

    @SubscribeEvent
    public static void registerRenderers(EntityRenderersEvent.RegisterRenderers event) {
        event.registerBlockEntityRenderer(ECBootstrap.MATRIX_ABSORBER_BE.get(), MatrixAbsorberRenderer::new);
    }

    // 只能经 DistExecutor 在客户端调用
    @Nullable
    public static Player localPlayer() {
        return Minecraft.getInstance().player;
    }
}
