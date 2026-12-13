package com.flameforge.essentialcraft5.client.vfx;

import com.flameforge.essentialcraft5.EssentialCraft5;
import com.mojang.blaze3d.vertex.ByteBufferBuilder;
import com.mojang.blaze3d.vertex.PoseStack;
import net.minecraft.client.Minecraft;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.RenderType;
import net.minecraft.client.renderer.culling.Frustum;
import net.neoforged.api.distmarker.Dist;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.client.event.ClientPlayerNetworkEvent;
import net.neoforged.neoforge.client.event.ClientTickEvent;
import net.neoforged.neoforge.client.event.RenderLevelStageEvent;
import net.neoforged.neoforge.event.level.LevelEvent;
import net.neoforged.bus.api.SubscribeEvent;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.SequencedMap;

// 先拷场景画扭曲，再画半透明的烟，最后画加色的光：光不被扭曲，边缘才利落。
// 每种渲染类型一块固定缓冲，互不打断；特效满了新来的不加，同粒子池。
@EventBusSubscriber(modid = EssentialCraft5.MODID, value = Dist.CLIENT)
public final class VfxEffects {

    public static final int MAX_EFFECTS = 512;
    private static final Logger LOGGER = LoggerFactory.getLogger("EssentialCraft5/Vfx");
    private static final List<VfxEffect> EFFECTS = new ArrayList<>();
    // 特效在自己的 tick 里再加特效（蓄满放出、命中再炸一下）时先放这里，等这一轮 removeIf 走完再并进去，不然会抛并发修改
    private static final List<VfxEffect> PENDING = new ArrayList<>();
    private static boolean ticking;
    private static MultiBufferSource.BufferSource buffers;
    private static boolean failed;
    public static int lastQuads;

    private VfxEffects() {
    }

    // 只在客户端主线程调
    public static void add(VfxEffect effect) {
        if (EFFECTS.size() + PENDING.size() < MAX_EFFECTS) {
            (ticking ? PENDING : EFFECTS).add(effect);
        }
    }

    public static int size() {
        return EFFECTS.size();
    }

    public static void clearAll() {
        EFFECTS.clear();
        PENDING.clear();
        VfxParticles.clear();
        VfxScreen.clear();
    }

    @SubscribeEvent
    public static void onVfxClientTick(ClientTickEvent.Post event) {
        Minecraft mc = Minecraft.getInstance();
        if (mc.level == null || mc.isPaused()) {
            return;
        }
        if (!EFFECTS.isEmpty()) {
            ticking = true;
            try {
                EFFECTS.removeIf(effect -> !effect.tick());
            } finally {
                ticking = false;
            }
        }
        if (!PENDING.isEmpty()) {
            EFFECTS.addAll(PENDING);
            PENDING.clear();
        }
        VfxParticles.tick();
        VfxScreen.tick();
    }

    @SubscribeEvent
    public static void onVfxRenderLevel(RenderLevelStageEvent event) {
        if (event.getStage() != RenderLevelStageEvent.Stage.AFTER_PARTICLES || failed) {
            return;
        }
        if (EFFECTS.isEmpty() && VfxParticles.count() == 0) {
            lastQuads = 0;
            return;
        }
        Minecraft mc = Minecraft.getInstance();
        ClientLevel level = mc.level;
        if (level == null || VfxCompat.renderingShadowPass()) {
            return;
        }
        try {
            render(event, level);
        } catch (RuntimeException e) {
            // 画特效出了错只关掉特效，不让整个游戏崩；日志里留一次完整堆栈
            failed = true;
            LOGGER.error("[特效] 渲染出错，本次游戏里不再画特效", e);
        }
    }

    private static void render(RenderLevelStageEvent event, ClientLevel level) {
        Vfx.beginFrame();
        boolean safe = Vfx.safeMode();
        boolean distortion = Vfx.distortionAllowed();
        float partialTick = event.getPartialTick().getGameTimeDeltaPartialTick(false);
        float time = level.getGameTime() + partialTick;
        PoseStack poseStack = event.getPoseStack();
        MultiBufferSource.BufferSource source = buffers();
        // 冲击帧压暗在特效之前单独提交：背景沉下去，特效画在上面照样亮（稳妥画法下不画）
        if (!safe && VfxScreen.drawImpactShade(source, poseStack.last().pose(), event.getCamera(), partialTick)) {
            source.endBatch(VfxRenderTypes.SCREEN_SHADE);
        }
        VfxDraw draw = new VfxDraw(source, poseStack.last().pose(), event.getCamera(), partialTick, time, safe, distortion);
        Frustum frustum = event.getFrustum();
        ticking = true;
        try {
            for (VfxEffect effect : EFFECTS) {
                if (frustum == null || frustum.isVisible(effect.bounds())) {
                    effect.render(draw);
                }
            }
        } finally {
            ticking = false;
        }
        VfxParticles.render(draw);
        if (draw.hasDistortion()) {
            if (distortion) {
                VfxScreen.captureScene();
            }
            source.endBatch(VfxRenderTypes.DISTORT);
        }
        for (RenderType type : VfxRenderTypes.all()) {
            if (type != VfxRenderTypes.DISTORT) {
                source.endBatch(type);
            }
        }
        // 速度线压在所有特效上面
        if (!safe && VfxScreen.drawSpeedLines(source, poseStack.last().pose(), event.getProjectionMatrix(), event.getCamera(), partialTick)) {
            source.endBatch(VfxRenderTypes.SCREEN_LINES);
        }
        lastQuads = draw.quads();
    }

    private static MultiBufferSource.BufferSource buffers() {
        if (buffers == null) {
            SequencedMap<RenderType, ByteBufferBuilder> fixed = new LinkedHashMap<>();
            for (RenderType type : VfxRenderTypes.all()) {
                fixed.put(type, new ByteBufferBuilder(type.bufferSize()));
            }
            buffers = MultiBufferSource.immediateWithBuffers(fixed, new ByteBufferBuilder(256));
        }
        return buffers;
    }

    @SubscribeEvent
    public static void onVfxLevelUnload(LevelEvent.Unload event) {
        if (event.getLevel().isClientSide()) {
            clearAll();
        }
    }

    @SubscribeEvent
    public static void onVfxLoggingOut(ClientPlayerNetworkEvent.LoggingOut event) {
        clearAll();
        failed = false;
    }
}
