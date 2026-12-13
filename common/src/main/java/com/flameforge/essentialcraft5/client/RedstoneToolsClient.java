package com.flameforge.essentialcraft5.client;

import com.flameforge.essentialcraft5.EssentialCraft5;
import com.flameforge.essentialcraft5.client.screen.RedstoneTransmitterScreen;
import com.flameforge.essentialcraft5.registry.ECRedstoneTools;
import net.minecraft.client.gui.screens.MenuScreens;
import net.minecraftforge.api.distmarker.Dist;
import net.minecraftforge.eventbus.api.SubscribeEvent;
import net.minecraftforge.fml.common.Mod;
import net.minecraftforge.fml.event.lifecycle.FMLClientSetupEvent;

// 拟态方块的伪装模型和颜色由 client/camo/CamoClient 统一管，这里不注册 BlockColor
@Mod.EventBusSubscriber(modid = EssentialCraft5.MODID, bus = Mod.EventBusSubscriber.Bus.MOD, value = Dist.CLIENT)
public final class RedstoneToolsClient {

    private RedstoneToolsClient() {
    }

    @SubscribeEvent
    public static void redstoneToolsClientSetup(FMLClientSetupEvent event) {
        event.enqueueWork(() -> MenuScreens.register(ECRedstoneTools.REDSTONE_TRANSMITTER_MENU.get(), RedstoneTransmitterScreen::new));
    }
}
