package com.flameforge.essentialcraft5.client;

import com.flameforge.essentialcraft5.EssentialCraft5;
import com.flameforge.essentialcraft5.client.render.MagicalChestRenderer;
import com.flameforge.essentialcraft5.client.render.MagicalDisplayRenderer;
import com.flameforge.essentialcraft5.client.screen.MagicalChestScreen;
import com.flameforge.essentialcraft5.registry.ECStorage;
import net.neoforged.api.distmarker.Dist;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.client.event.EntityRenderersEvent;
import net.neoforged.neoforge.client.event.RegisterMenuScreensEvent;
import net.neoforged.bus.api.SubscribeEvent;

// 物品栏里的箱子用原作的 JSON 模型（models/block/legacy_chest.json），不用物品渲染器
@EventBusSubscriber(modid = EssentialCraft5.MODID, bus = EventBusSubscriber.Bus.MOD, value = Dist.CLIENT)
public final class StorageClient {

    private StorageClient() {
    }

    @SubscribeEvent
    public static void storageMenuScreens(RegisterMenuScreensEvent event) {
        event.register(ECStorage.MAGICAL_CHEST_MENU.get(), MagicalChestScreen::new);
        event.register(ECStorage.VOID_CHEST_MENU.get(), MagicalChestScreen::new);
    }

    @SubscribeEvent
    public static void storageLayers(EntityRenderersEvent.RegisterLayerDefinitions event) {
        event.registerLayerDefinition(MagicalChestRenderer.LAYER, MagicalChestRenderer::createLayer);
    }

    @SubscribeEvent
    public static void storageRenderers(EntityRenderersEvent.RegisterRenderers event) {
        event.registerBlockEntityRenderer(ECStorage.MAGICAL_CHEST_BE.get(), MagicalChestRenderer::new);
        event.registerBlockEntityRenderer(ECStorage.VOID_CHEST_BE.get(), MagicalChestRenderer::new);
        event.registerBlockEntityRenderer(ECStorage.MAGICAL_DISPLAY_BE.get(), MagicalDisplayRenderer::new);
    }
}
