package com.flameforge.essentialcraft5.client;

import com.flameforge.essentialcraft5.EssentialCraft5;
import com.flameforge.essentialcraft5.client.screen.CrafterScreen;
import com.flameforge.essentialcraft5.client.screen.CraftingFrameScreen;
import com.flameforge.essentialcraft5.registry.ECCrafter;
import net.minecraft.client.gui.screens.Screen;
import net.neoforged.api.distmarker.Dist;
import net.neoforged.neoforge.client.event.RegisterMenuScreensEvent;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;

@EventBusSubscriber(modid = EssentialCraft5.MODID, bus = EventBusSubscriber.Bus.MOD, value = Dist.CLIENT)
public final class CrafterClient {

    private CrafterClient() {
    }

    @SubscribeEvent
    public static void crafterMenuScreens(RegisterMenuScreensEvent event) {
        event.register(ECCrafter.CRAFTER_MENU.get(), CrafterScreen::new);
        event.register(ECCrafter.CRAFTING_FRAME_MENU.get(), CraftingFrameScreen::new);
    }

    /** 合成框架的物品提示里「按住 Shift 列出样板」用（按键状态只在客户端有） */
    public static Boolean hasShiftDown() {
        return Screen.hasShiftDown();
    }
}
