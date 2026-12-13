package com.flameforge.essentialcraft5.client.boss;

import com.flameforge.essentialcraft5.EssentialCraft5;
import com.flameforge.essentialcraft5.entity.boss.CalamityHeartEntity;
import com.flameforge.essentialcraft5.network.S2CBossFxPacket;
import net.minecraft.client.DeltaTracker;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.Font;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.player.LocalPlayer;
import net.minecraft.network.chat.Component;
import net.minecraft.util.FormattedCharSequence;
import net.minecraft.util.Mth;
import net.neoforged.api.distmarker.Dist;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.client.event.ClientPlayerNetworkEvent;
import net.neoforged.neoforge.client.event.ClientTickEvent;
import net.neoforged.neoforge.client.event.ViewportEvent;
import net.neoforged.bus.api.SubscribeEvent;

import java.util.ArrayDeque;
import java.util.Deque;

// 三种都用 registerUnbound 登记：打倒那一刻实体已经在死。名字只淡入淡出，不闪、不做亮度突变。
// 镜头只加 roll / pitch 偏移，不改真实朝向和准星；名字、横幅是 HUD 文字，跟着 F1 一起隐藏，镜头震动不受 F1 影响。
@EventBusSubscriber(modid = EssentialCraft5.MODID, value = Dist.CLIENT)
public final class CalamityHeartOverlay {

    private static final int TITLE_FADE_IN = 10;
    private static final int TITLE_FADE_OUT = 15;
    private static final int BANNER_TICKS = 60;
    private static final int BANNER_FADE = 8;
    private static final int BANNER_QUEUE = 3;
    public static final float SHAKE_MAX_DEGREES = 1.2F;
    private static final float TITLE_SCALE = 4F;
    private static final float SUB_SCALE = 1.5F;
    private static final float BANNER_SCALE = 2F;
    private static final int TITLE_SPACING = 3;
    private static final int ENGRAVE_SHADOW = 0x1A100A;
    private static final int ENGRAVE_FACE = 0xEFE6D2;
    // 只追加，编号和 CalamityHeartEntity.BANNER_* 对应
    private static final String[] BANNERS = {
            "pillar", "pillar", "pillar", "pillar",
            "unbalanced", "converge", "collapse", "reraise", "unraveling", "defeated",
            "combo.eclipse", "combo.nightfall", "combo.miasma_shade", "combo.molten_rift"
    };

    private record Banner(int id, int color) {
    }

    private static long clientTicks;
    private static int titleAspect = -1;
    private static long titleStart;
    private static int titleTicks;
    private static final Deque<Banner> QUEUE = new ArrayDeque<>();
    private static Banner banner;
    private static long bannerStart;
    private static float shakeStrength;
    private static long shakeStart;
    private static int shakeTicks;

    private CalamityHeartOverlay() {
    }

    public static void register() {
        BossFxClient.registerUnbound(S2CBossFxPacket.INTRO, packet -> title(Math.round(packet.a()), Math.round(packet.b())));
        BossFxClient.registerUnbound(S2CBossFxPacket.BANNER, packet -> banner(Math.round(packet.a()), Math.round(packet.b())));
        BossFxClient.registerUnbound(S2CBossFxPacket.SHAKE, packet -> shake(packet.a(), Math.round(packet.b())));
    }

    public static void title(int aspect, int ticks) {
        titleAspect = Math.floorMod(aspect, 4);
        titleStart = clientTicks;
        titleTicks = Math.max(TITLE_FADE_IN + TITLE_FADE_OUT, ticks);
    }

    public static void banner(int id, int color) {
        if (id < 0 || id >= BANNERS.length) {
            return;
        }
        if (QUEUE.size() >= BANNER_QUEUE) {
            QUEUE.pollFirst();
        }
        QUEUE.addLast(new Banner(id, color & 0xFFFFFF));
    }

    public static void shake(float strength, int ticks) {
        float s = Mth.clamp(strength, 0F, 1F);
        if (s <= 0F || ticks <= 0) {
            return;
        }
        if (s >= currentShake(0F)) {
            shakeStrength = s;
            shakeStart = clientTicks;
            shakeTicks = Math.min(20, ticks);
        }
    }

    public static int bright(int rgb) {
        int r = (rgb >> 16) & 0xFF;
        int g = (rgb >> 8) & 0xFF;
        int b = rgb & 0xFF;
        for (int i = 0; i < 12 && (0.2126F * r + 0.7152F * g + 0.0722F * b) / 255F < 0.42F; i++) {
            r += (255 - r) / 4;
            g += (255 - g) / 4;
            b += (255 - b) / 4;
        }
        return (r << 16) | (g << 8) | b;
    }

    @SubscribeEvent
    public static void calamityOverlayTick(ClientTickEvent.Post event) {
        if (Minecraft.getInstance().isPaused()) {
            return;
        }
        clientTicks++;
        if (titleAspect >= 0 && clientTicks - titleStart > titleTicks) {
            titleAspect = -1;
        }
        if (banner != null && clientTicks - bannerStart > BANNER_TICKS) {
            banner = null;
        }
        if (banner == null && titleAspect < 0 && !QUEUE.isEmpty()) {
            banner = QUEUE.pollFirst();
            bannerStart = clientTicks;
        }
    }

    @SubscribeEvent
    public static void calamityOverlayLogout(ClientPlayerNetworkEvent.LoggingOut event) {
        clear();
    }

    // 展示厅每张开拍前也调，免得上一张的横幅挡着排队
    public static void clear() {
        titleAspect = -1;
        banner = null;
        QUEUE.clear();
        shakeStrength = 0F;
    }

    private static float currentShake(float partialTick) {
        if (shakeStrength <= 0F || shakeTicks <= 0) {
            return 0F;
        }
        float t = (clientTicks - shakeStart + partialTick) / shakeTicks;
        if (t >= 1F) {
            return 0F;
        }
        float left = 1F - Math.max(0F, t);
        return shakeStrength * left * left;
    }

    @SubscribeEvent
    public static void calamityOverlayCamera(ViewportEvent.ComputeCameraAngles event) {
        float partial = (float) event.getPartialTick();
        float strength = currentShake(partial);
        if (strength <= 0.001F || !BossFxClientConfig.cameraShake()) {
            return;
        }
        Minecraft minecraft = Minecraft.getInstance();
        LocalPlayer player = minecraft.player;
        if (player == null || player.isCreative() || player.isSpectator()) {
            return;
        }
        float screen = minecraft.options.screenEffectScale().get().floatValue();
        float amplitude = SHAKE_MAX_DEGREES * strength * screen;
        if (amplitude <= 0.001F) {
            return;
        }
        float time = clientTicks + partial;
        float roll = (Mth.sin(time * 2.9F) * 0.7F + Mth.sin(time * 4.7F + 1.3F) * 0.3F) * amplitude;
        float pitch = (Mth.sin(time * 3.6F + 0.7F) * 0.6F + Mth.sin(time * 5.3F + 2.1F) * 0.4F) * amplitude * 0.6F;
        event.setRoll(event.getRoll() + roll);
        event.setPitch(event.getPitch() + pitch);
    }

    public static void render(GuiGraphics graphics, DeltaTracker delta) {
        Minecraft minecraft = Minecraft.getInstance();
        if (minecraft.options.hideGui || titleAspect < 0 && banner == null) {
            return;
        }
        float partialTick = delta.getGameTimeDeltaPartialTick(false);
        int width = graphics.guiWidth();
        int height = graphics.guiHeight();
        Font font = minecraft.font;
        if (titleAspect >= 0) {
            float t = clientTicks - titleStart + partialTick;
            float alpha = fade(t, titleTicks, TITLE_FADE_IN, TITLE_FADE_OUT);
            if (alpha > 0.02F) {
                drawTitle(graphics, font, width, height, CalamityHeartEntity.Aspect.byId(titleAspect), alpha);
            }
        } else if (banner != null) {
            float t = clientTicks - bannerStart + partialTick;
            float alpha = fade(t, BANNER_TICKS, BANNER_FADE, BANNER_FADE);
            if (alpha > 0.02F) {
                drawBanner(graphics, font, width, height, banner, alpha);
            }
        }
    }

    private static float fade(float t, int total, int in, int out) {
        if (t < 0F || t > total) {
            return 0F;
        }
        float a = Math.min(1F, t / Math.max(1, in));
        return Math.min(a, Math.max(0F, (total - t) / Math.max(1, out)));
    }

    private static void drawTitle(GuiGraphics graphics, Font font, int width, int height, CalamityHeartEntity.Aspect main, float alpha) {
        String name = Component.translatable("entity.essentialcraft5.calamity_heart").getString();
        int spaced = spacedWidth(font, name);
        float centerY = height * 0.30F;
        graphics.pose().pushPose();
        graphics.pose().translate(width / 2F, centerY, 0F);
        graphics.pose().scale(TITLE_SCALE, TITLE_SCALE, 1F);
        int x = -spaced / 2;
        int y = -font.lineHeight / 2;
        drawSpaced(graphics, font, name, x + 1, y + 1, argb(ENGRAVE_SHADOW, alpha * 0.85F));
        drawSpaced(graphics, font, name, x, y, argb(ENGRAVE_FACE, alpha));
        graphics.pose().popPose();

        int color = bright(main.color());
        Component sub = Component.translatable("title.essentialcraft5.calamity_heart.sub", Component.translatable(main.event().nameKey()));
        int subWidth = font.width(sub);
        float subY = centerY + font.lineHeight * TITLE_SCALE * 0.5F + 10F;
        graphics.pose().pushPose();
        graphics.pose().translate(width / 2F, subY, 0F);
        graphics.pose().scale(SUB_SCALE, SUB_SCALE, 1F);
        graphics.drawString(font, sub, -subWidth / 2 + 1, 1, argb(ENGRAVE_SHADOW, alpha * 0.8F), false);
        graphics.drawString(font, sub, -subWidth / 2, 0, argb(color, alpha), false);
        graphics.pose().popPose();

        int half = (int) (spaced * TITLE_SCALE / 2F) + 12;
        int lineY = (int) (subY + font.lineHeight * SUB_SCALE * 0.5F);
        int reach = Math.min(120, width / 2 - half - 8);
        for (int i = 0; i < reach; i += 2) {
            float a = alpha * 0.8F * (1F - i / (float) Math.max(1, reach));
            int c = argb(color, a);
            graphics.fill(width / 2 + half + i, lineY, width / 2 + half + i + 2, lineY + 1, c);
            graphics.fill(width / 2 - half - i - 2, lineY, width / 2 - half - i, lineY + 1, c);
        }
    }

    private static void drawBanner(GuiGraphics graphics, Font font, int width, int height, Banner banner, float alpha) {
        String name = BANNERS[banner.id()];
        Component title;
        Component sub;
        if (banner.id() < 4) {
            CalamityHeartEntity.Aspect aspect = CalamityHeartEntity.Aspect.byId(banner.id());
            title = Component.translatable("banner.essentialcraft5.calamity_heart.pillar", Component.translatable(aspect.event().nameKey()));
            // 解开了哪一处由封印那边的动作栏说（最后一根倒下时没有这条横幅，那一句照样有）
            sub = Component.translatable("message.essentialcraft5.calamity_heart.shield_down");
        } else {
            title = Component.translatable("banner.essentialcraft5.calamity_heart." + name);
            sub = Component.translatable("banner.essentialcraft5.calamity_heart." + name + ".sub");
        }
        int color = bright(banner.color());
        float y = height * 0.24F;
        int titleWidth = font.width(title);
        graphics.pose().pushPose();
        graphics.pose().translate(width / 2F, y, 0F);
        graphics.pose().scale(BANNER_SCALE, BANNER_SCALE, 1F);
        graphics.drawString(font, title, -titleWidth / 2 + 1, 1, argb(ENGRAVE_SHADOW, alpha * 0.8F), false);
        graphics.drawString(font, title, -titleWidth / 2, 0, argb(color, alpha), false);
        graphics.pose().popPose();
        FormattedCharSequence line = sub.getVisualOrderText();
        int subWidth = font.width(line);
        int subY = (int) (y + font.lineHeight * BANNER_SCALE + 4);
        graphics.drawString(font, line, width / 2 - subWidth / 2, subY, argb(0xE0DCD4, alpha), true);
    }

    private static int spacedWidth(Font font, String text) {
        int w = 0;
        for (int i = 0; i < text.length(); ) {
            int cp = text.codePointAt(i);
            w += font.width(new String(Character.toChars(cp))) + TITLE_SPACING;
            i += Character.charCount(cp);
        }
        return Math.max(0, w - TITLE_SPACING);
    }

    private static void drawSpaced(GuiGraphics graphics, Font font, String text, int x, int y, int argb) {
        int cx = x;
        for (int i = 0; i < text.length(); ) {
            int cp = text.codePointAt(i);
            String ch = new String(Character.toChars(cp));
            graphics.drawString(font, ch, cx, y, argb, false);
            cx += font.width(ch) + TITLE_SPACING;
            i += Character.charCount(cp);
        }
    }

    // alpha 太小时给 0x05：字体把小于 4 的透明度当成不透明
    private static int argb(int rgb, float alpha) {
        int a = Mth.clamp((int) (alpha * 255F), 5, 255);
        return (a << 24) | (rgb & 0xFFFFFF);
    }
}
