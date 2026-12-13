package com.flameforge.essentialcraft5.client;

import com.flameforge.essentialcraft5.EssentialCraft5;
import com.flameforge.essentialcraft5.client.screen.ChargingChamberScreen;
import com.flameforge.essentialcraft5.client.screen.MoonWellScreen;
import com.flameforge.essentialcraft5.item.BoundGemItem;
import com.flameforge.essentialcraft5.item.MRUStorageItem;
import com.flameforge.essentialcraft5.registry.ECItems;
import com.flameforge.essentialcraft5.registry.ECMenus;
import net.minecraft.client.renderer.item.ItemProperties;
import net.minecraft.world.item.Item;
import net.neoforged.api.distmarker.Dist;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.client.event.RegisterColorHandlersEvent;
import net.neoforged.neoforge.client.event.RegisterMenuScreensEvent;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.event.lifecycle.FMLClientSetupEvent;

@EventBusSubscriber(modid = EssentialCraft5.MODID, bus = EventBusSubscriber.Bus.MOD, value = Dist.CLIENT)
public final class ECClient {

    private ECClient() {
    }

    @SubscribeEvent
    public static void ecMenuScreens(RegisterMenuScreensEvent event) {
        event.register(ECMenus.MOON_WELL.get(), MoonWellScreen::new);
        event.register(ECMenus.CHARGING_CHAMBER.get(), ChargingChamberScreen::new);
    }

    @SubscribeEvent
    public static void clientSetup(FMLClientSetupEvent event) {
        event.enqueueWork(() -> {
            ItemProperties.register(ECItems.BOUND_GEM.get(), BoundGemItem.BOUND_PREDICATE,
                    (stack, level, entity, seed) -> BoundGemItem.isBound(stack) ? 1F : 0F);
        });
    }

    @SubscribeEvent
    public static void itemColors(RegisterColorHandlersEvent.Item event) {
        Item[] storages = {
                ECItems.SOUL_SHARD.get(), ECItems.SOUL_SPHERE.get(), ECItems.DARK_SOUL_MATTER.get(),
                ECItems.RED_SOUL_MATTER.get(), ECItems.MATTER_OF_ETERNITY.get()
        };
        event.register((stack, tintIndex) -> tintIndex == 0 ? 0xFF000000 | MRUStorageItem.fillColor(stack) : -1, storages);
    }
}
