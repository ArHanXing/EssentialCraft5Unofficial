package com.flameforge.essentialcraft5.client;

import com.flameforge.essentialcraft5.EssentialCraft5;
import com.flameforge.essentialcraft5.item.EmberInlayItem;
import com.flameforge.essentialcraft5.registry.ECEmberForge;
import net.minecraft.ChatFormatting;
import net.minecraft.network.chat.Component;
import net.neoforged.api.distmarker.Dist;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.client.event.RegisterColorHandlersEvent;
import net.neoforged.neoforge.event.entity.player.ItemTooltipEvent;
import net.neoforged.bus.api.EventPriority;
import net.neoforged.bus.api.SubscribeEvent;

@EventBusSubscriber(modid = EssentialCraft5.MODID, bus = EventBusSubscriber.Bus.MOD, value = Dist.CLIENT)
public final class EmberInlayClient {

    private EmberInlayClient() {
    }

    @SubscribeEvent
    public static void emberInlayItemColors(RegisterColorHandlersEvent.Item event) {
        event.register(EmberInlayItem::tint, ECEmberForge.EMBER_INLAY.get());
    }

    // 排在 LOW，放在别的模组加的行后面、紧跟物品自己的说明
    @EventBusSubscriber(modid = EssentialCraft5.MODID, value = Dist.CLIENT)
    public static final class EmberInlayTooltips {

        private EmberInlayTooltips() {
        }

        @SubscribeEvent(priority = EventPriority.LOW)
        public static void onEmberInlayTooltip(ItemTooltipEvent event) {
            EmberInlayItem.inlayOf(event.getItemStack()).ifPresent(pair -> {
                int at = Math.min(1, event.getToolTip().size());
                event.getToolTip().add(at, Component.translatable("tooltip.essentialcraft5.ember_inlay.weapon",
                        EmberInlayItem.emberName(pair.first()), EmberInlayItem.emberName(pair.second()), EmberInlayItem.effectNames(pair))
                        .withStyle(ChatFormatting.GOLD));
            });
        }
    }
}
