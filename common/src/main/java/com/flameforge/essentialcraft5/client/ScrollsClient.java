package com.flameforge.essentialcraft5.client;

import com.flameforge.essentialcraft5.EssentialCraft5;
import com.flameforge.essentialcraft5.client.guide.data.GuideUnlocks;
import com.flameforge.essentialcraft5.item.AncientScrollItem;
import com.flameforge.essentialcraft5.lore.ScrollVolumes;
import com.flameforge.essentialcraft5.registry.ECScrolls;
import net.minecraftforge.api.distmarker.Dist;
import net.minecraftforge.client.event.RegisterColorHandlersEvent;
import net.minecraftforge.eventbus.api.SubscribeEvent;
import net.minecraftforge.fml.common.Mod;

// 读过没有直接查本人收到的隐藏进度：完成的进度原版一定会同步给本人。
// 刚进世界、进度包还没到的那一两刻按没读过算，服务端读完时还会再判一次
@Mod.EventBusSubscriber(modid = EssentialCraft5.MODID, bus = Mod.EventBusSubscriber.Bus.MOD, value = Dist.CLIENT)
public final class ScrollsClient {

    private ScrollsClient() {
    }

    @SubscribeEvent
    public static void scrollsItemColors(RegisterColorHandlersEvent.Item event) {
        event.register(AncientScrollItem::tint, ECScrolls.ANCIENT_SCROLL.get());
    }

    public static boolean isRead(int volume) {
        return ScrollVolumes.valid(volume) && GuideUnlocks.isDone(ScrollVolumes.advancement(volume));
    }
}
