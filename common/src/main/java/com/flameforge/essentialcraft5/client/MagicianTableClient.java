package com.flameforge.essentialcraft5.client;

import com.flameforge.essentialcraft5.EssentialCraft5;
import com.flameforge.essentialcraft5.api.MagicianTableUpgrades;
import com.flameforge.essentialcraft5.client.render.MagicianTableRenderer;
import com.flameforge.essentialcraft5.client.screen.MagicianTableScreen;
import com.flameforge.essentialcraft5.registry.ECMagicianTable;
import net.minecraft.ChatFormatting;
import net.minecraft.network.chat.Component;
import net.neoforged.api.distmarker.Dist;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.client.event.EntityRenderersEvent;
import net.neoforged.neoforge.event.entity.player.ItemTooltipEvent;
import net.neoforged.neoforge.client.event.RegisterMenuScreensEvent;
import net.neoforged.bus.api.SubscribeEvent;

@EventBusSubscriber(modid = EssentialCraft5.MODID, bus = EventBusSubscriber.Bus.MOD, value = Dist.CLIENT)
public final class MagicianTableClient {

    private MagicianTableClient() {
    }

    @SubscribeEvent
    public static void magicianTableMenuScreens(RegisterMenuScreensEvent event) {
        event.register(ECMagicianTable.MAGICIAN_TABLE_MENU.get(), MagicianTableScreen::new);
    }

    @SubscribeEvent
    public static void registerRenderers(EntityRenderersEvent.RegisterRenderers event) {
        event.registerBlockEntityRenderer(ECMagicianTable.MAGICIAN_TABLE_BE.get(), MagicianTableRenderer::new);
    }

    // 原作没有这行，只在研究书里讲，不写出来玩家很难知道哪些物品能当升级
    @EventBusSubscriber(modid = EssentialCraft5.MODID, bus = EventBusSubscriber.Bus.GAME, value = Dist.CLIENT)
    public static final class UpgradeTooltips {

        private UpgradeTooltips() {
        }

        @SubscribeEvent
        public static void onTooltip(ItemTooltipEvent event) {
            MagicianTableUpgrades.Upgrade upgrade = MagicianTableUpgrades.get(event.getItemStack());
            if (upgrade != null) {
                event.getToolTip().add(Component.translatable("tooltip.essentialcraft5.magician_table_upgrade",
                        MagicianTableUpgrades.format(upgrade.efficiency())).withStyle(ChatFormatting.GRAY));
            }
        }
    }
}
