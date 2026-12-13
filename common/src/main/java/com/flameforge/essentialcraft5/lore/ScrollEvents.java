package com.flameforge.essentialcraft5.lore;

import com.flameforge.essentialcraft5.EssentialCraft5;
import net.minecraft.server.level.ServerPlayer;
import net.minecraftforge.event.entity.player.PlayerEvent;
import net.minecraftforge.eventbus.api.SubscribeEvent;
import net.minecraftforge.fml.common.Mod;

// 读完一卷时已经判过集齐；登录这次补的是改过开关的老存档：门开着时读了前五卷、后来门关了，登录时补发集齐的进度。
// 处理器名带模块前缀，同包里不能和别的事件类撞名。
@Mod.EventBusSubscriber(modid = EssentialCraft5.MODID)
public final class ScrollEvents {

    private ScrollEvents() {
    }

    @SubscribeEvent
    public static void onScrollLogin(PlayerEvent.PlayerLoggedInEvent event) {
        if (event.getEntity() instanceof ServerPlayer player) {
            ScrollVolumes.tryAwardComplete(player);
        }
    }
}
