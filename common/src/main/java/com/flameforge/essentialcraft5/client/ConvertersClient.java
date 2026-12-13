package com.flameforge.essentialcraft5.client;

import com.flameforge.essentialcraft5.EssentialCraft5;
import com.flameforge.essentialcraft5.client.screen.MRUConverterScreen;
import com.flameforge.essentialcraft5.registry.ECConverters;
import net.neoforged.api.distmarker.Dist;
import net.neoforged.neoforge.client.event.RegisterMenuScreensEvent;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;

// 没有方块实体渲染器：渲染层写在模型 JSON 里，侧面输出口的待机 / 工作两种样子靠方块状态 active 换模型
@EventBusSubscriber(modid = EssentialCraft5.MODID, bus = EventBusSubscriber.Bus.MOD, value = Dist.CLIENT)
public final class ConvertersClient {

    private ConvertersClient() {
    }

    @SubscribeEvent
    public static void convertersMenuScreens(RegisterMenuScreensEvent event) {
        event.register(ECConverters.MRU_CONVERTER_MENU.get(), MRUConverterScreen::new);
    }
}
