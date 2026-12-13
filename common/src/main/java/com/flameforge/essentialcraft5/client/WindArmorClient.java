package com.flameforge.essentialcraft5.client;

import com.flameforge.essentialcraft5.client.vfx.gear.GearVfx;
import com.flameforge.essentialcraft5.EssentialCraft5;
import com.flameforge.essentialcraft5.item.WindGearEvents;
import net.minecraft.client.Minecraft;
import net.minecraft.client.player.LocalPlayer;
import net.neoforged.api.distmarker.Dist;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;

import java.lang.ref.WeakReference;
import net.neoforged.neoforge.event.tick.PlayerTickEvent;

// 位置本来就由客户端定、服务端照着挪，所以空中跳不加包；原版服务端收移动包时就清了摔落距离，旁人看的粒子由服务端从移动包认出来放。
// 只认空中新按下的跳跃：上一刻按着、或上一刻还在地上时按下的都不算，那一下原版已经拿去地面起跳了，免得一按跳两下。
// 次数、速度读 SERVER 配置 general.wind_armor，进服后是服务器同步来的值。
// 读 LocalPlayer.input.jumping，在 PlayerTickEvent.Post 判断，速度下一刻生效
@EventBusSubscriber(modid = EssentialCraft5.MODID, value = Dist.CLIENT)
public final class WindArmorClient {

    private static WeakReference<LocalPlayer> tracked = new WeakReference<>(null);
    private static boolean wasJumping;
    private static boolean wasGrounded = true;
    private static int used;

    private WindArmorClient() {
    }

    @SubscribeEvent
    public static void windArmorClientTick(PlayerTickEvent.Post event) {
        if (!event.getEntity().level().isClientSide()) {
            return;
        }
        if (event.getEntity() instanceof LocalPlayer player && player == Minecraft.getInstance().player) {
            tick(player);
        }
    }

    private static void tick(LocalPlayer player) {
        boolean jumping = player.input.jumping;
        if (tracked.get() != player) {
            tracked = new WeakReference<>(player);
            wasJumping = jumping;
            wasGrounded = true;
            used = 0;
            return;
        }
        boolean pressed = jumping && !wasJumping;
        wasJumping = jumping;
        boolean grounded = player.onGround() || player.isInWater() || player.isInLava() || player.onClimbable() || player.isPassenger();
        boolean groundedBefore = wasGrounded;
        wasGrounded = grounded;
        if (grounded) {
            used = 0;
            return;
        }
        if (!WindGearEvents.isAirJumpPress(pressed, grounded, groundedBefore)) {
            return;
        }
        if (WindGearEvents.airJump(player, used)) {
            used++;
            WindGearEvents.airJumpEffects(player);
            GearVfx.localAirJump(player);
        }
    }
}
