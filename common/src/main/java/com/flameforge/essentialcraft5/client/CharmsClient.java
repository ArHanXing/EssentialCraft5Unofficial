package com.flameforge.essentialcraft5.client;

import com.flameforge.essentialcraft5.EssentialCraft5;
import com.flameforge.essentialcraft5.item.MagicalWingsItem;
import com.flameforge.essentialcraft5.network.WingsFlight;
import net.minecraft.client.Minecraft;
import net.minecraft.world.item.Item;
import net.minecraftforge.api.distmarker.Dist;
import net.minecraftforge.event.TickEvent;
import net.minecraftforge.eventbus.api.SubscribeEvent;
import net.minecraftforge.fml.LogicalSide;
import net.minecraftforge.fml.common.Mod;
import net.minecraftforge.registries.ForgeRegistries;

// 要在本地玩家每刻开头、移动之前调 clientWornTick。
// 原作在 Baubles 的 onWornTick 里读跳跃键，这里读 options.keyJump，开着界面时不算按住。
@Mod.EventBusSubscriber(modid = EssentialCraft5.MODID, value = Dist.CLIENT)
public final class CharmsClient {

    private CharmsClient() {
    }

    @SubscribeEvent
    public static void onCharmsLocalPlayerTick(TickEvent.PlayerTickEvent event) {
        if (event.phase != TickEvent.Phase.START || event.side != LogicalSide.CLIENT) {
            return;
        }
        Minecraft minecraft = Minecraft.getInstance();
        if (event.player != minecraft.player || minecraft.player == null) {
            return;
        }
        // 按注册名取（和 WingsFlight 一样），不在这里加载 ECCharms：模块没接线时类加载会往已经关门的 DeferredRegister 里登记
        Item wings = ForgeRegistries.ITEMS.getValue(WingsFlight.WINGS_ID);
        if (!(wings instanceof MagicalWingsItem)) {
            return;
        }
        boolean jumpHeld = minecraft.screen == null && minecraft.options.keyJump.isDown();
        MagicalWingsItem.clientWornTick(minecraft.player, wings, jumpHeld);
    }
}
