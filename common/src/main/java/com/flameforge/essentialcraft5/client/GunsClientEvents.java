package com.flameforge.essentialcraft5.client;

import com.flameforge.essentialcraft5.EssentialCraft5;
import com.flameforge.essentialcraft5.item.GunItem;
import net.minecraft.client.Minecraft;
import net.minecraft.client.player.LocalPlayer;
import net.minecraft.util.Mth;
import net.minecraft.world.InteractionHand;
import net.minecraftforge.api.distmarker.Dist;
import net.minecraftforge.client.event.ComputeFovModifierEvent;
import net.minecraftforge.client.event.RenderGuiOverlayEvent;
import net.minecraftforge.client.event.RenderHandEvent;
import net.minecraftforge.client.event.ScreenEvent;
import net.minecraftforge.client.event.ViewportEvent;
import net.minecraftforge.client.gui.overlay.VanillaGuiOverlay;
import net.minecraftforge.eventbus.api.EventPriority;
import net.minecraftforge.eventbus.api.SubscribeEvent;
import net.minecraftforge.fml.common.Mod;

// 原版 GameRenderer.tickFov 把视野系数压在 0.1 以下不去，原作的虚空 12×、恶魔 16× 狙击镜实际都是 10×；
// 倍率超过 10 时在最终视野角上再乘 10 / 倍率，随原版的平滑进度渐入。
// 第三人称照常显示枪，原作连第三人称的枪一起换成了空模型。
@Mod.EventBusSubscriber(modid = EssentialCraft5.MODID, value = Dist.CLIENT)
public final class GunsClientEvents {

    /** 原版视野系数的下限 0.1 对应的倍率 */
    private static final float VANILLA_MAX_ZOOM = 10F;
    private static final double VANILLA_MIN_MODIFIER = 0.1D;

    private GunsClientEvents() {
    }

    @SubscribeEvent
    public static void onGunFovModifier(ComputeFovModifierEvent event) {
        float zoom = GunsClient.activeZoom(event.getPlayer());
        if (zoom > 0F) {
            event.setNewFovModifier(1F / zoom);
        }
    }

    @SubscribeEvent
    public static void onGunComputeFov(ViewportEvent.ComputeFov event) {
        if (!event.usedConfiguredFov()) {
            return;
        }
        Minecraft minecraft = Minecraft.getInstance();
        if (minecraft.player == null || event.getCamera().getEntity() != minecraft.player) {
            return;
        }
        float zoom = GunsClient.activeZoom(minecraft.player);
        if (zoom <= VANILLA_MAX_ZOOM) {
            return;
        }
        double configured = minecraft.options.fov().get();
        if (configured <= 0D) {
            return;
        }
        // 当前（平滑中的）视野系数；到了原版下限 0.1 才乘满 10 / 倍率
        double modifier = event.getFOV() / configured;
        double progress = Mth.clamp((1D - modifier) / (1D - VANILLA_MIN_MODIFIER), 0D, 1D);
        event.setFOV(event.getFOV() * Mth.lerp(progress, 1D, VANILLA_MAX_ZOOM / zoom));
    }

    // 原版只在 Minecraft.handleKeybinds 里发「松开使用」包，界面开着时按键处理不跑，服务端会一直当你按着、接着开火（加特林最多打完一匣约 33 秒）。
    // 会出事的：多人游戏里按 Esc、切出窗口；骑着坐骑按 E（只发「打开物品栏」包），模组由服务端打开的界面。
    // 界面里还能把手上的枪换掉，服务端靠 GunItem.canContinueUsing 拦，这里让客户端连这条路都走不到。
    // 排 LOWEST，被别的监听取消的打开不管；E / T 这类原版本来会松开的，这里先松开，原版看到已经不在使用就不再发。
    @SubscribeEvent(priority = EventPriority.LOWEST)
    public static void onGunScreenOpening(ScreenEvent.Opening event) {
        Minecraft minecraft = Minecraft.getInstance();
        LocalPlayer player = minecraft.player;
        if (player == null || minecraft.gameMode == null || !player.isUsingItem() || !(player.getUseItem().getItem() instanceof GunItem)) {
            return;
        }
        minecraft.gameMode.releaseUsingItem(player);
    }

    @SubscribeEvent
    public static void onGunRenderHand(RenderHandEvent event) {
        if (event.getHand() == InteractionHand.MAIN_HAND && GunsClient.sniperScoped()) {
            event.setCanceled(true);
        }
    }

    @SubscribeEvent
    public static void onGunRenderOverlay(RenderGuiOverlayEvent.Pre event) {
        if (event.getOverlay().id().equals(VanillaGuiOverlay.CROSSHAIR.id()) && GunsClient.sniperScoped()) {
            event.setCanceled(true);
        }
    }
}
