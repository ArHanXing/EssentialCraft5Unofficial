package com.flameforge.essentialcraft5.client;

import com.flameforge.essentialcraft5.EssentialCraft5;
import com.flameforge.essentialcraft5.client.screen.RedstoneTransmitterScreen;
import com.flameforge.essentialcraft5.registry.ECRedstoneTools;
import net.neoforged.api.distmarker.Dist;
import net.neoforged.neoforge.client.event.RegisterMenuScreensEvent;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;

// 拟态方块的伪装模型和颜色由 client/camo/CamoClient 统一管，这里不注册 BlockColor
@EventBusSubscriber(modid = EssentialCraft5.MODID, bus = EventBusSubscriber.Bus.MOD, value = Dist.CLIENT)
public final class RedstoneToolsClient {

    private RedstoneToolsClient() {
    }

    @SubscribeEvent
    public static void redstoneToolsMenuScreens(RegisterMenuScreensEvent event) {
        event.register(ECRedstoneTools.REDSTONE_TRANSMITTER_MENU.get(), RedstoneTransmitterScreen::new);
    }
}
