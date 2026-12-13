package com.flameforge.essentialcraft5.client.hoanna;

import com.flameforge.essentialcraft5.EssentialCraft5;
import com.flameforge.essentialcraft5.hoanna.portal.HoannaPortalTracker;
import com.flameforge.essentialcraft5.hoanna.portal.PortalOverlayCurve;
import com.flameforge.essentialcraft5.registry.ECHoannaPortal;
import com.mojang.blaze3d.systems.RenderSystem;
import com.mojang.blaze3d.vertex.VertexConsumer;
import net.minecraft.client.DeltaTracker;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.player.LocalPlayer;
import net.minecraft.client.renderer.RenderType;
import net.minecraft.client.resources.sounds.SimpleSoundInstance;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.util.Mth;
import net.minecraft.world.entity.Entity;
import net.neoforged.api.distmarker.Dist;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.client.event.ClientPlayerNetworkEvent;
import net.neoforged.neoforge.client.event.ClientTickEvent;
import net.neoforged.neoforge.client.event.RegisterGuiLayersEvent;
import net.neoforged.neoforge.client.gui.VanillaGuiLayers;
import net.neoforged.bus.api.EventPriority;
import net.neoforged.bus.api.SubscribeEvent;
import org.joml.Matrix4f;

import javax.annotation.Nullable;

// 海纳尔之门不调 handleInsidePortal，不会出原版下界门的紫色旋转叠层；客户端自己计时、不发包，门方块的 entityInside 在客户端也会对本地玩家触发。
// 服务端「站在门里冷却不减」的规则这里照做一份，所以到了对面站在门里不会看到绿色。
@EventBusSubscriber(modid = EssentialCraft5.MODID, value = Dist.CLIENT)
public final class HoannaPortalOverlay {

    /** 暗角颜色：门贴图的绿 #00C02A */
    private static final float COLOR_R = 0x00 / 255F;
    private static final float COLOR_G = 0xC0 / 255F;
    private static final float COLOR_B = 0x2A / 255F;
    /** HUD 覆盖层的深度（原版暗角、霜冻覆盖层都画在 −90） */
    private static final float OVERLAY_Z = -90F;

    private static int ticks;
    private static int lastInside = Integer.MIN_VALUE / 2;
    /** 已经等了几刻（同服务端的计数：在门里 +1，离开每刻 −4） */
    private static int insideTicks;
    private static int heldCooldown;
    private static float strength;
    private static float previousStrength;
    @Nullable
    private static Float showroomStrength;

    private HoannaPortalOverlay() {
    }

    public static void inside(Entity entity) {
        Minecraft minecraft = Minecraft.getInstance();
        if (entity == minecraft.player) {
            lastInside = ticks;
        }
    }

    public static void setShowroomStrength(@Nullable Float value) {
        showroomStrength = value;
    }

    @SubscribeEvent
    public static void onHoannaPortalClientTick(ClientTickEvent.Post event) {
        Minecraft minecraft = Minecraft.getInstance();
        LocalPlayer player = minecraft.player;
        if (player == null || minecraft.level == null) {
            reset();
            return;
        }
        if (minecraft.isPaused()) {
            return;
        }
        previousStrength = strength;
        // 开关同服务端：关掉时只有主世界这边不计时，在海纳尔照样有暗角（回程照常）
        boolean in = lastInside == ticks && !player.isPassenger() && !player.isVehicle() && ECHoannaPortal.Config.portalEnabledIn(minecraft.level);
        if (in && player.isOnPortalCooldown()) {
            // 同服务端：站在门里冷却不减、不低于 20，不计时
            if (heldCooldown == 0) {
                heldCooldown = Math.max(player.getPortalCooldown(), HoannaPortalTracker.MIN_HELD_COOLDOWN);
            }
            player.setPortalCooldown(heldCooldown);
            in = false;
        } else if (!in) {
            heldCooldown = 0;
        }
        int wait = HoannaPortalTracker.waitTicks(player);
        float target = 0F;
        if (in && insideTicks < wait + PortalOverlayCurve.STALL_TICKS) {
            if (insideTicks == 0 && strength <= 0F) {
                minecraft.getSoundManager().play(SimpleSoundInstance.forLocalAmbience(SoundEvents.PORTAL_TRIGGER,
                        player.getRandom().nextFloat() * 0.4F + 0.8F, 0.25F));
            }
            insideTicks++;
            target = PortalOverlayCurve.progress(insideTicks, wait);
        } else if (!in) {
            insideTicks = Math.max(0, insideTicks - HoannaPortalTracker.DECAY_PER_TICK);
        }
        strength = PortalOverlayCurve.step(strength, target, wait);
        ticks++;
    }

    @SubscribeEvent
    public static void onHoannaPortalLoggingOut(ClientPlayerNetworkEvent.LoggingOut event) {
        reset();
    }

    private static void reset() {
        insideTicks = 0;
        heldCooldown = 0;
        strength = 0F;
        previousStrength = 0F;
    }

    static void render(GuiGraphics graphics, DeltaTracker delta) {
        int width = graphics.guiWidth();
        int height = graphics.guiHeight();
        float partialTick = delta.getGameTimeDeltaPartialTick(false);
        Minecraft minecraft = Minecraft.getInstance();
        float value = showroomStrength != null ? showroomStrength : Mth.lerp(partialTick, previousStrength, strength);
        float alpha = PortalOverlayCurve.alpha(value, minecraft.options.screenEffectScale().get());
        if (alpha <= 0.004F) {
            return;
        }
        RenderSystem.enableBlend();
        RenderSystem.defaultBlendFunc();
        RenderSystem.disableDepthTest();
        float t = Math.min(width, height) * PortalOverlayCurve.BAND;
        float w = width;
        float h = height;
        Matrix4f pose = graphics.pose().last().pose();
        VertexConsumer buffer = graphics.bufferSource().getBuffer(RenderType.gui());
        // 四条梯形带，在对角线上接缝；顶点顺序和 GuiGraphics.fill 同一个绕向（同 MatrixHitEffects.renderVignette）
        band(buffer, pose, 0F, 0F, alpha, t, t, 0F, w - t, t, 0F, w, 0F, alpha);
        band(buffer, pose, 0F, 0F, alpha, 0F, h, alpha, t, h - t, 0F, t, t, 0F);
        band(buffer, pose, t, h - t, 0F, 0F, h, alpha, w, h, alpha, w - t, h - t, 0F);
        band(buffer, pose, w - t, t, 0F, w - t, h - t, 0F, w, h, alpha, w, 0F, alpha);
        graphics.flush();
    }

    private static void band(VertexConsumer buffer, Matrix4f pose, float x0, float y0, float a0, float x1, float y1, float a1,
                             float x2, float y2, float a2, float x3, float y3, float a3) {
        buffer.addVertex(pose, x0, y0, OVERLAY_Z).setColor(COLOR_R, COLOR_G, COLOR_B, a0);
        buffer.addVertex(pose, x1, y1, OVERLAY_Z).setColor(COLOR_R, COLOR_G, COLOR_B, a1);
        buffer.addVertex(pose, x2, y2, OVERLAY_Z).setColor(COLOR_R, COLOR_G, COLOR_B, a2);
        buffer.addVertex(pose, x3, y3, OVERLAY_Z).setColor(COLOR_R, COLOR_G, COLOR_B, a3);
    }

    @EventBusSubscriber(modid = EssentialCraft5.MODID, value = Dist.CLIENT, bus = EventBusSubscriber.Bus.MOD)
    public static final class HoannaPortalOverlayRegistration {

        private HoannaPortalOverlayRegistration() {
        }

        // 辐射晕影、首领画面也挂在准星下面，同一个锚点上后登记的离准星近：最后登记才能稳在它们上面（1.20.1 就在它们上面）
        @SubscribeEvent(priority = EventPriority.LOWEST)
        public static void registerHoannaPortalOverlay(RegisterGuiLayersEvent event) {
            event.registerBelow(VanillaGuiLayers.CROSSHAIR, EssentialCraft5.id("hoanna_portal"), HoannaPortalOverlay::render);
        }
    }
}
