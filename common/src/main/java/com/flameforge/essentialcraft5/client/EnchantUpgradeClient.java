package com.flameforge.essentialcraft5.client;

import com.flameforge.essentialcraft5.EssentialCraft5;
import com.flameforge.essentialcraft5.client.render.EnchantUpgraderRenderer;
import com.flameforge.essentialcraft5.client.screen.EnchantUpgraderScreen;
import com.flameforge.essentialcraft5.registry.ECEnchantUpgrade;
import net.neoforged.api.distmarker.Dist;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.client.event.EntityRenderersEvent;
import net.neoforged.neoforge.client.event.RegisterMenuScreensEvent;
import net.neoforged.bus.api.SubscribeEvent;

@EventBusSubscriber(modid = EssentialCraft5.MODID, bus = EventBusSubscriber.Bus.MOD, value = Dist.CLIENT)
public final class EnchantUpgradeClient {

    private EnchantUpgradeClient() {
    }

    @SubscribeEvent
    public static void enchantUpgradeMenuScreens(RegisterMenuScreensEvent event) {
        event.register(ECEnchantUpgrade.AMPLIFIER_MENU.get(), EnchantUpgraderScreen::new);
        event.register(ECEnchantUpgrade.ASCENDER_MENU.get(), EnchantUpgraderScreen::new);
    }

    @SubscribeEvent
    public static void enchantUpgradeRenderers(EntityRenderersEvent.RegisterRenderers event) {
        event.registerBlockEntityRenderer(ECEnchantUpgrade.AMPLIFIER_BE.get(), EnchantUpgraderRenderer::new);
        event.registerBlockEntityRenderer(ECEnchantUpgrade.ASCENDER_BE.get(), EnchantUpgraderRenderer::new);
    }
}
