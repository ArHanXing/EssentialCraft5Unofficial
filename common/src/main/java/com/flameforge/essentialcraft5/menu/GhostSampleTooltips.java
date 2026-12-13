package com.flameforge.essentialcraft5.menu;

import com.flameforge.essentialcraft5.EssentialCraft5;
import net.minecraft.ChatFormatting;
import net.minecraft.network.chat.Component;
import net.neoforged.api.distmarker.Dist;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.event.entity.player.ItemTooltipEvent;
import net.neoforged.bus.api.SubscribeEvent;

// 哈希样本在界面上显示成不带附加数据的那个物品，不说明的话玩家会以为样本丢了内容。
@EventBusSubscriber(modid = EssentialCraft5.MODID, bus = EventBusSubscriber.Bus.GAME, value = Dist.CLIENT)
public final class GhostSampleTooltips {

    private GhostSampleTooltips() {
    }

    @SubscribeEvent
    public static void onGhostSampleTooltip(ItemTooltipEvent event) {
        if (GhostSlots.isHashed(event.getItemStack())) {
            event.getToolTip().add(Component.translatable("tooltip.essentialcraft5.ghost_sample.hashed").withStyle(ChatFormatting.GRAY));
        }
    }
}
