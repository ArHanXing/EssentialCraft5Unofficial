package com.flameforge.essentialcraft5.client;

import com.flameforge.essentialcraft5.EssentialCraft5;
import com.flameforge.essentialcraft5.item.MagicalWingsItem;
import com.flameforge.essentialcraft5.network.WingsFlight;
import net.minecraft.client.Minecraft;
import net.minecraft.world.item.Item;
import net.neoforged.api.distmarker.Dist;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.minecraft.core.registries.BuiltInRegistries;
import net.neoforged.neoforge.event.tick.PlayerTickEvent;

// 要在本地玩家每刻开头、移动之前调 clientWornTick。
// 原作在 Baubles 的 onWornTick 里读跳跃键，这里读 options.keyJump，开着界面时不算按住。
@EventBusSubscriber(modid = EssentialCraft5.MODID, value = Dist.CLIENT)
public final class CharmsClient {

    private CharmsClient() {
    }

    @SubscribeEvent
    public static void onCharmsLocalPlayerTick(PlayerTickEvent.Pre event) {
        if (!event.getEntity().level().isClientSide()) {
            return;
        }
        Minecraft minecraft = Minecraft.getInstance();
        if (event.getEntity() != minecraft.player || minecraft.player == null) {
            return;
        }
        // 按注册名取（和 WingsFlight 一样），不在这里加载 ECCharms：模块没接线时类加载会往已经关门的 DeferredRegister 里登记
        Item wings = BuiltInRegistries.ITEM.get(WingsFlight.WINGS_ID);
        if (!(wings instanceof MagicalWingsItem)) {
            return;
        }
        boolean jumpHeld = minecraft.screen == null && minecraft.options.keyJump.isDown();
        MagicalWingsItem.clientWornTick(minecraft.player, wings, jumpHeld);
    }
}
