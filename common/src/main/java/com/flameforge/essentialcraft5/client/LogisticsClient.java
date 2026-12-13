package com.flameforge.essentialcraft5.client;

import com.flameforge.essentialcraft5.EssentialCraft5;
import com.flameforge.essentialcraft5.client.screen.FilterScreen;
import com.flameforge.essentialcraft5.client.screen.MagicalHopperScreen;
import com.flameforge.essentialcraft5.registry.ECLogistics;
import net.minecraft.client.gui.screens.Screen;
import net.neoforged.api.distmarker.Dist;
import net.neoforged.neoforge.client.event.RegisterMenuScreensEvent;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;

// FilterItem 先判 FMLEnvironment.dist.isClient() 再调 hasShiftDown，专用服不加载这个类
@EventBusSubscriber(modid = EssentialCraft5.MODID, bus = EventBusSubscriber.Bus.MOD, value = Dist.CLIENT)
public final class LogisticsClient {

    private LogisticsClient() {
    }

    @SubscribeEvent
    public static void logisticsMenuScreens(RegisterMenuScreensEvent event) {
        event.register(ECLogistics.MAGICAL_HOPPER_MENU.get(), MagicalHopperScreen::new);
        event.register(ECLogistics.FILTER_MENU.get(), FilterScreen::new);
    }

    public static Boolean hasShiftDown() {
        return Screen.hasShiftDown();
    }
}
