package com.flameforge.essentialcraft5.client;

import com.flameforge.essentialcraft5.EssentialCraft5;
import com.flameforge.essentialcraft5.client.screen.WeaponMakerScreen;
import com.flameforge.essentialcraft5.registry.ECWeaponMaker;
import net.neoforged.api.distmarker.Dist;
import net.neoforged.neoforge.client.event.RegisterMenuScreensEvent;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;

@EventBusSubscriber(modid = EssentialCraft5.MODID, bus = EventBusSubscriber.Bus.MOD, value = Dist.CLIENT)
public final class WeaponMakerClient {

    private WeaponMakerClient() {
    }

    @SubscribeEvent
    public static void weaponMakerMenuScreens(RegisterMenuScreensEvent event) {
        event.register(ECWeaponMaker.WEAPON_MAKER_MENU.get(), WeaponMakerScreen::new);
    }
}
