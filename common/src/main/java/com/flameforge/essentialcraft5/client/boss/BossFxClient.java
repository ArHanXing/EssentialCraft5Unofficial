package com.flameforge.essentialcraft5.client.boss;

import com.flameforge.essentialcraft5.EssentialCraft5;
import com.flameforge.essentialcraft5.entity.boss.BossFxRules;
import com.flameforge.essentialcraft5.network.S2CBossFxPacket;
import com.mojang.blaze3d.systems.RenderSystem;
import com.mojang.blaze3d.vertex.VertexConsumer;
import net.minecraft.client.DeltaTracker;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.client.renderer.RenderType;
import net.minecraft.world.entity.Entity;
import net.neoforged.api.distmarker.Dist;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.client.event.ClientPlayerNetworkEvent;
import net.neoforged.neoforge.client.event.ClientTickEvent;
import net.neoforged.bus.api.SubscribeEvent;
import org.joml.Matrix4f;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

import java.util.HashMap;
import java.util.HashSet;
import java.util.Iterator;
import java.util.LinkedHashMap;
import java.util.Map;
import java.util.Set;
import java.util.function.Consumer;

// 服务端只在开始、换相、结束时发一次，怎么淡、什么时候消失由这里管；首领没了而结束事件没收到时每刻查一遍，自己淡出。
// 边缘晕影只画屏幕四边，最浓 0.20；强度和颜色改目标都各自走满 200 刻淡过去，换相不跳色。
// 闪光是唯一的亮度突变：全局至少隔 200 刻、峰值不超过 0.35，开了隐藏闪电闪烁时峰值 1/3、间隔翻倍。
// 都乘原版屏幕扭曲效果滑块，screen_effects 关掉一律不画；按 F1 不隐藏，这是画面效果，不是 HUD。
@EventBusSubscriber(modid = EssentialCraft5.MODID, value = Dist.CLIENT)
public final class BossFxClient {

    private static final Logger LOGGER = LoggerFactory.getLogger("EssentialCraft5/BossFx");
    /** HUD 覆盖层的深度（同辐射晕影：原版暗角、霜冻覆盖层都画在 −90） */
    private static final float OVERLAY_Z = -90F;
    // 类型 255 留给展示厅，真的画面类型别用
    private static final int SHOWROOM_TYPE = 255;

    // 只在首领找得到、还活着时调
    @FunctionalInterface
    public interface Handler {
        void handle(S2CBossFxPacket packet, Entity boss);
    }

    private record Key(int type, int entityId) {
    }

    private static final class Edge {
        final BossFxRules.ColorFade color = new BossFxRules.ColorFade();
        final BossFxRules.Fade fade = new BossFxRules.Fade();
    }

    private static final Map<Integer, Handler> HANDLERS = new HashMap<>();
    private static final Map<Integer, Consumer<S2CBossFxPacket>> UNBOUND = new HashMap<>();
    private static final Set<Integer> WARNED = new HashSet<>();
    private static final Map<Key, Edge> EDGES = new LinkedHashMap<>();
    private static final BossFxRules.FlashLimiter LIMITER = new BossFxRules.FlashLimiter();
    private static long clientTicks;
    private static float flashPeak;
    private static int flashRgb;
    private static long flashStart = Long.MIN_VALUE / 2;

    private BossFxClient() {
    }

    // 同一类型后登记的顶掉前一个；在 FMLClientSetupEvent.enqueueWork 里调
    public static void register(int type, Handler handler) {
        HANDLERS.put(type & 0xFF, handler);
    }

    // 名字大字、横幅、镜头震动这类：打倒那一刻实体已经在死，可能先于包没了。同一类型别再用 register 登记
    public static void registerUnbound(int type, Consumer<S2CBossFxPacket> handler) {
        UNBOUND.put(type & 0xFF, handler);
    }

    // a 是强度 0~1（0 淡出），b 是颜色 RGB 整数直接写成 float，24 位以内是精确的
    public static void registerEdge(int type) {
        register(type, (packet, boss) -> edge(packet.type(), packet.entityId(), Math.round(packet.b()), packet.a()));
    }

    public static void handle(S2CBossFxPacket packet) {
        ClientLevel level = Minecraft.getInstance().level;
        if (level == null) {
            return;
        }
        Consumer<S2CBossFxPacket> unbound = UNBOUND.get(packet.type());
        if (unbound != null) {
            unbound.accept(packet);
            return;
        }
        Entity boss = level.getEntity(packet.entityId());
        if (boss == null || !boss.isAlive()) {
            return;
        }
        Handler handler = HANDLERS.get(packet.type());
        if (handler == null) {
            if (WARNED.add(packet.type())) {
                LOGGER.warn("首领画面：类型 {} 没有登记处理器，忽略", packet.type());
            }
            return;
        }
        handler.handle(packet, boss);
    }

    public static void edge(int type, int entityId, int rgb, float strength) {
        Key key = new Key(type & 0xFF, entityId);
        Edge edge = EDGES.get(key);
        if (edge == null) {
            if (!(strength > 0F)) {
                return;
            }
            edge = new Edge();
            edge.color.snap(rgb);
            EDGES.put(key, edge);
        } else {
            edge.color.retarget(rgb);
        }
        edge.fade.retarget(strength);
    }

    public static void clear(int type, int entityId) {
        Edge edge = EDGES.get(new Key(type & 0xFF, entityId));
        if (edge != null) {
            edge.fade.retarget(0F);
        }
    }

    public static boolean flash(int rgb, float peak) {
        Minecraft minecraft = Minecraft.getInstance();
        boolean reduced = minecraft.options.hideLightningFlash().get();
        if (!BossFxClientConfig.screenEffects() || !LIMITER.tryFlash(clientTicks, BossFxRules.flashInterval(reduced))) {
            return false;
        }
        flashRgb = rgb & 0xFFFFFF;
        flashPeak = BossFxRules.flashPeak(peak, reduced);
        flashStart = clientTicks;
        return true;
    }

    public static void showroomEdge(int rgb, float strength) {
        EDGES.clear();
        if (strength > 0F) {
            Edge edge = new Edge();
            edge.color.snap(rgb);
            edge.fade.retarget(strength);
            for (int i = 0; i <= BossFxRules.FADE_TICKS; i++) {
                edge.fade.tick();
            }
            EDGES.put(new Key(SHOWROOM_TYPE, -1), edge);
        }
    }

    @SubscribeEvent
    public static void onBossFxClientTick(ClientTickEvent.Post event) {
        Minecraft minecraft = Minecraft.getInstance();
        if (minecraft.isPaused()) {
            return;
        }
        clientTicks++;
        if (EDGES.isEmpty()) {
            return;
        }
        ClientLevel level = minecraft.level;
        Iterator<Map.Entry<Key, Edge>> it = EDGES.entrySet().iterator();
        while (it.hasNext()) {
            Map.Entry<Key, Edge> entry = it.next();
            Edge edge = entry.getValue();
            if (entry.getKey().type() != SHOWROOM_TYPE) {
                Entity boss = level == null ? null : level.getEntity(entry.getKey().entityId());
                if (boss == null || !boss.isAlive()) {
                    edge.fade.retarget(0F);
                }
            }
            edge.fade.tick();
            edge.color.tick();
            if (edge.fade.finished()) {
                it.remove();
            }
        }
    }

    @SubscribeEvent
    public static void onBossFxLoggingOut(ClientPlayerNetworkEvent.LoggingOut event) {
        EDGES.clear();
        LIMITER.reset();
        flashStart = Long.MIN_VALUE / 2;
    }

    public static void render(GuiGraphics graphics, DeltaTracker delta) {
        if (!BossFxClientConfig.screenEffects()) {
            return;
        }
        float screen = Minecraft.getInstance().options.screenEffectScale().get().floatValue();
        if (screen <= 0F) {
            return;
        }
        float partialTick = delta.getGameTimeDeltaPartialTick(false);
        int width = graphics.guiWidth();
        int height = graphics.guiHeight();
        float flash = BossFxRules.flashAlpha(flashPeak, clientTicks - flashStart + partialTick) * screen;
        if (EDGES.isEmpty() && flash <= 0.004F) {
            return;
        }
        RenderSystem.enableBlend();
        RenderSystem.defaultBlendFunc();
        RenderSystem.disableDepthTest();
        Matrix4f pose = graphics.pose().last().pose();
        VertexConsumer buffer = graphics.bufferSource().getBuffer(RenderType.gui());
        if (!EDGES.isEmpty()) {
            float sum = 0F;
            for (Edge edge : EDGES.values()) {
                sum += BossFxRules.edgeAlpha(edge.fade.value(partialTick));
            }
            float scale = BossFxRules.edgeScale(sum) * screen;
            float band = Math.min(width, height) * BossFxRules.EDGE_BAND;
            for (Edge edge : EDGES.values()) {
                float alpha = BossFxRules.edgeAlpha(edge.fade.value(partialTick)) * scale;
                if (alpha > 0.002F) {
                    edgeBands(buffer, pose, edge.color.value(partialTick), alpha, band, width, height);
                }
            }
        }
        if (flash > 0.004F) {
            float r = ((flashRgb >> 16) & 0xFF) / 255F;
            float g = ((flashRgb >> 8) & 0xFF) / 255F;
            float b = (flashRgb & 0xFF) / 255F;
            quad(buffer, pose, r, g, b, 0F, 0F, flash, 0F, height, flash, width, height, flash, width, 0F, flash);
        }
        graphics.flush();
    }

    private static void edgeBands(VertexConsumer buffer, Matrix4f pose, int rgb, float alpha, float band, float w, float h) {
        float r = ((rgb >> 16) & 0xFF) / 255F;
        float g = ((rgb >> 8) & 0xFF) / 255F;
        float b = (rgb & 0xFF) / 255F;
        quad(buffer, pose, r, g, b, 0F, 0F, alpha, band, band, 0F, w - band, band, 0F, w, 0F, alpha);
        quad(buffer, pose, r, g, b, 0F, 0F, alpha, 0F, h, alpha, band, h - band, 0F, band, band, 0F);
        quad(buffer, pose, r, g, b, band, h - band, 0F, 0F, h, alpha, w, h, alpha, w - band, h - band, 0F);
        quad(buffer, pose, r, g, b, w - band, band, 0F, w - band, h - band, 0F, w, h, alpha, w, 0F, alpha);
    }

    private static void quad(VertexConsumer buffer, Matrix4f pose, float r, float g, float b,
                             float x0, float y0, float a0, float x1, float y1, float a1,
                             float x2, float y2, float a2, float x3, float y3, float a3) {
        buffer.addVertex(pose, x0, y0, OVERLAY_Z).setColor(r, g, b, a0);
        buffer.addVertex(pose, x1, y1, OVERLAY_Z).setColor(r, g, b, a1);
        buffer.addVertex(pose, x2, y2, OVERLAY_Z).setColor(r, g, b, a2);
        buffer.addVertex(pose, x3, y3, OVERLAY_Z).setColor(r, g, b, a3);
    }
}
