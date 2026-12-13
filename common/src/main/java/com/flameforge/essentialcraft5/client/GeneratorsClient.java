package com.flameforge.essentialcraft5.client;

import com.flameforge.essentialcraft5.EssentialCraft5;
import com.flameforge.essentialcraft5.client.render.RayTowerRenderer;
import com.flameforge.essentialcraft5.client.screen.ColdDistillatorScreen;
import com.flameforge.essentialcraft5.client.screen.HeatGeneratorScreen;
import com.flameforge.essentialcraft5.client.screen.NaturalFurnaceScreen;
import com.flameforge.essentialcraft5.client.screen.RayTowerScreen;
import com.flameforge.essentialcraft5.registry.ECGenerators;
import net.neoforged.api.distmarker.Dist;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.client.event.EntityRenderersEvent;
import net.neoforged.neoforge.client.event.RegisterMenuScreensEvent;
import net.neoforged.bus.api.SubscribeEvent;

@EventBusSubscriber(modid = EssentialCraft5.MODID, bus = EventBusSubscriber.Bus.MOD, value = Dist.CLIENT)
public final class GeneratorsClient {

    private GeneratorsClient() {
    }

    @SubscribeEvent
    public static void generatorsMenuScreens(RegisterMenuScreensEvent event) {
        event.register(ECGenerators.HEAT_GENERATOR_MENU.get(), HeatGeneratorScreen::new);
        event.register(ECGenerators.NATURAL_FURNACE_MENU.get(), NaturalFurnaceScreen::new);
        event.register(ECGenerators.COLD_DISTILLATOR_MENU.get(), ColdDistillatorScreen::new);
        event.register(ECGenerators.RAY_TOWER_MENU.get(), RayTowerScreen::new);
    }

    @SubscribeEvent
    public static void registerRenderers(EntityRenderersEvent.RegisterRenderers event) {
        event.registerBlockEntityRenderer(ECGenerators.RAY_TOWER_BE.get(), RayTowerRenderer::new);
    }
}
