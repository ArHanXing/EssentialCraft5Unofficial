package com.flameforge.essentialcraft5.client.hoanna;

import com.flameforge.essentialcraft5.EssentialCraft5;
import com.flameforge.essentialcraft5.api.IPlayerData;
import com.flameforge.essentialcraft5.hoanna.HoannaVisuals;
import com.flameforge.essentialcraft5.player.PlayerDataEvents;
import com.mojang.blaze3d.systems.RenderSystem;
import com.mojang.blaze3d.vertex.VertexConsumer;
import net.minecraft.client.DeltaTracker;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.player.LocalPlayer;
import net.minecraft.client.renderer.RenderType;
import net.minecraft.util.Mth;
import net.neoforged.api.distmarker.Dist;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.client.event.ClientPlayerNetworkEvent;
import net.neoforged.neoforge.client.event.ClientTickEvent;
import net.neoforged.bus.api.SubscribeEvent;
import org.joml.Matrix4f;

import javax.annotation.Nullable;

// 原作没有。用 EC 自己的暗紫，不用核绿；每刻往目标平滑 0.1，辐射每秒才变一次，画面不跳。
// 不限在海纳尔：离开后辐射慢慢消退，晕影跟着淡。
@EventBusSubscriber(modid = EssentialCraft5.MODID, value = Dist.CLIENT)
public final class RadiationOverlay {

    /** HUD 覆盖层的深度（原版暗角、霜冻覆盖层都画在 −90；RenderType.gui() 会写深度，画在 0 会挡住之后画在 −90 的快捷栏） */
    private static final float OVERLAY_Z = -90F;

    private static float alphaPrev;
    private static float alphaNow;
    @Nullable
    private static Integer showroomRadiation;

    private RadiationOverlay() {
    }

    public static void setShowroomRadiation(@Nullable Integer radiation) {
        showroomRadiation = radiation;
        if (radiation != null) {
            alphaPrev = alphaNow = HoannaVisuals.vignetteAlpha(radiation);
        }
    }

    @SubscribeEvent
    public static void onRadiationOverlayClientTick(ClientTickEvent.Post event) {
        Minecraft minecraft = Minecraft.getInstance();
        if (minecraft.isPaused()) {
            return;
        }
        LocalPlayer player = minecraft.player;
        alphaPrev = alphaNow;
        Integer forced = showroomRadiation;
        if (forced != null) {
            alphaNow = HoannaVisuals.vignetteAlpha(forced);
            return;
        }
        int radiation = 0;
        if (player != null) {
            IPlayerData data = PlayerDataEvents.get(player);
            radiation = data != null ? data.getRadiation() : 0;
        }
        alphaNow = HoannaVisuals.approach(alphaNow, HoannaVisuals.vignetteAlpha(radiation), HoannaVisuals.RADIATION_VIGNETTE_RATE);
    }

    @SubscribeEvent
    public static void onRadiationOverlayLoggingOut(ClientPlayerNetworkEvent.LoggingOut event) {
        alphaPrev = alphaNow = 0F;
        showroomRadiation = null;
    }

    public static void render(GuiGraphics graphics, DeltaTracker delta) {
        int width = graphics.guiWidth();
        int height = graphics.guiHeight();
        float partialTick = delta.getGameTimeDeltaPartialTick(false);
        float alpha = Mth.lerp(partialTick, alphaPrev, alphaNow);
        if (alpha <= 0.004F) {
            return;
        }
        RenderSystem.enableBlend();
        RenderSystem.defaultBlendFunc();
        RenderSystem.disableDepthTest();
        float band = Math.min(width, height) * HoannaVisuals.RADIATION_VIGNETTE_BAND;
        float w = width;
        float h = height;
        float r = HoannaVisuals.red(HoannaVisuals.RADIATION_VIGNETTE_COLOR);
        float g = HoannaVisuals.green(HoannaVisuals.RADIATION_VIGNETTE_COLOR);
        float b = HoannaVisuals.blue(HoannaVisuals.RADIATION_VIGNETTE_COLOR);
        Matrix4f pose = graphics.pose().last().pose();
        VertexConsumer buffer = graphics.bufferSource().getBuffer(RenderType.gui());
        // 四条梯形带（外沿 alpha、内沿 0），在对角线上接缝；顶点顺序和 GuiGraphics.fill 同一个绕向（照 MatrixHitEffects）
        band(buffer, pose, r, g, b, 0F, 0F, alpha, band, band, 0F, w - band, band, 0F, w, 0F, alpha);
        band(buffer, pose, r, g, b, 0F, 0F, alpha, 0F, h, alpha, band, h - band, 0F, band, band, 0F);
        band(buffer, pose, r, g, b, band, h - band, 0F, 0F, h, alpha, w, h, alpha, w - band, h - band, 0F);
        band(buffer, pose, r, g, b, w - band, band, 0F, w - band, h - band, 0F, w, h, alpha, w, 0F, alpha);
        graphics.flush();
    }

    private static void band(VertexConsumer buffer, Matrix4f pose, float r, float g, float b,
                             float x0, float y0, float a0, float x1, float y1, float a1,
                             float x2, float y2, float a2, float x3, float y3, float a3) {
        buffer.addVertex(pose, x0, y0, OVERLAY_Z).setColor(r, g, b, a0);
        buffer.addVertex(pose, x1, y1, OVERLAY_Z).setColor(r, g, b, a1);
        buffer.addVertex(pose, x2, y2, OVERLAY_Z).setColor(r, g, b, a2);
        buffer.addVertex(pose, x3, y3, OVERLAY_Z).setColor(r, g, b, a3);
    }
}
