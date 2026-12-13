package com.flameforge.essentialcraft5.client;

import com.flameforge.essentialcraft5.EssentialCraft5;
import com.flameforge.essentialcraft5.client.render.CrystalFormerRenderer;
import com.flameforge.essentialcraft5.client.render.ElementalCrystalRenderer;
import com.flameforge.essentialcraft5.client.screen.CrystalFormerScreen;
import com.flameforge.essentialcraft5.item.ElementalCrystalItem;
import com.flameforge.essentialcraft5.registry.ECCrystal;
import net.minecraft.client.renderer.item.ItemProperties;
import net.minecraft.client.renderer.item.ClampedItemPropertyFunction;
import net.neoforged.api.distmarker.Dist;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.client.event.EntityRenderersEvent;
import net.neoforged.neoforge.client.event.RegisterColorHandlersEvent;
import net.neoforged.neoforge.client.event.RegisterMenuScreensEvent;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.event.lifecycle.FMLClientSetupEvent;

@EventBusSubscriber(modid = EssentialCraft5.MODID, bus = EventBusSubscriber.Bus.MOD, value = Dist.CLIENT)
public final class CrystalClient {

    private CrystalClient() {
    }

    @SubscribeEvent
    public static void crystalMenuScreens(RegisterMenuScreensEvent event) {
        event.register(ECCrystal.CRYSTAL_FORMER_MENU.get(), CrystalFormerScreen::new);
    }

    @SubscribeEvent
    public static void clientSetup(FMLClientSetupEvent event) {
        event.enqueueWork(() -> {
            // 属性值 = 档位 / 20，物品模型的 override 按 ElementalCrystalItem.stageThreshold(1~20) 写
            ItemProperties.register(ECCrystal.ELEMENTAL_CRYSTAL.get().asItem(), ElementalCrystalItem.SIZE_PREDICATE,
                    (ClampedItemPropertyFunction) (stack, level, entity, seed) -> ElementalCrystalItem.sizeProperty(stack));
        });
    }

    @SubscribeEvent
    public static void registerRenderers(EntityRenderersEvent.RegisterRenderers event) {
        event.registerBlockEntityRenderer(ECCrystal.ELEMENTAL_CRYSTAL_BE.get(), ElementalCrystalRenderer::new);
        event.registerBlockEntityRenderer(ECCrystal.CRYSTAL_FORMER_BE.get(), CrystalFormerRenderer::new);
    }

    @SubscribeEvent
    public static void itemColors(RegisterColorHandlersEvent.Item event) {
        event.register((stack, tintIndex) -> tintIndex == 0 ? ElementalCrystalItem.color(stack) : -1, ECCrystal.ELEMENTAL_CRYSTAL.get());
    }
}
