package com.flameforge.essentialcraft5.client;

import com.flameforge.essentialcraft5.EssentialCraft5;
import com.flameforge.essentialcraft5.blockentity.MagicalJukeboxBlockEntity;
import com.flameforge.essentialcraft5.blockentity.MagicalRepairerBlockEntity;
import com.flameforge.essentialcraft5.client.render.DeviceItemRenderer;
import com.flameforge.essentialcraft5.client.render.MagicalEnchanterRenderer;
import com.flameforge.essentialcraft5.client.screen.MagicalEnchanterScreen;
import com.flameforge.essentialcraft5.client.screen.MagicalJukeboxScreen;
import com.flameforge.essentialcraft5.client.screen.MagicalRepairerScreen;
import com.flameforge.essentialcraft5.client.screen.PotionSpreaderScreen;
import com.flameforge.essentialcraft5.registry.ECDevices;
import net.neoforged.api.distmarker.Dist;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.client.event.EntityRenderersEvent;
import net.neoforged.neoforge.client.event.RegisterMenuScreensEvent;
import net.neoforged.bus.api.SubscribeEvent;

// 药水扩散器原作没有 TESR，只在客户端方块实体里冒药水粒子
@EventBusSubscriber(modid = EssentialCraft5.MODID, bus = EventBusSubscriber.Bus.MOD, value = Dist.CLIENT)
public final class DevicesClient {

    private DevicesClient() {
    }

    @SubscribeEvent
    public static void devicesMenuScreens(RegisterMenuScreensEvent event) {
        event.register(ECDevices.MAGICAL_REPAIRER_MENU.get(), MagicalRepairerScreen::new);
        event.register(ECDevices.MAGICAL_ENCHANTER_MENU.get(), MagicalEnchanterScreen::new);
        event.register(ECDevices.POTION_SPREADER_MENU.get(), PotionSpreaderScreen::new);
        event.register(ECDevices.MAGICAL_JUKEBOX_MENU.get(), MagicalJukeboxScreen::new);
    }

    @SubscribeEvent
    public static void registerRenderers(EntityRenderersEvent.RegisterRenderers event) {
        event.registerBlockEntityRenderer(ECDevices.MAGICAL_REPAIRER_BE.get(),
                DeviceItemRenderer.spinning(MagicalRepairerBlockEntity.SLOT_ITEM));
        event.registerBlockEntityRenderer(ECDevices.MAGICAL_ENCHANTER_BE.get(), MagicalEnchanterRenderer::new);
        event.registerBlockEntityRenderer(ECDevices.MAGICAL_JUKEBOX_BE.get(),
                DeviceItemRenderer.fixed(MagicalJukeboxBlockEntity.SLOT_RECORD, 90F));
    }
}
