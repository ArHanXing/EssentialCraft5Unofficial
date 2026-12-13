package com.flameforge.essentialcraft5.client.render;

import com.flameforge.essentialcraft5.EssentialCraft5;
import com.flameforge.essentialcraft5.client.vfx.Vfx;
import com.flameforge.essentialcraft5.client.vfx.VfxMode;
import com.flameforge.essentialcraft5.client.vfx.VfxPalette;
import com.flameforge.essentialcraft5.client.vfx.VfxParticles;
import com.flameforge.essentialcraft5.client.vfx.VfxPlasma;
import com.flameforge.essentialcraft5.client.vfx.machine.CoilVfx;
import com.flameforge.essentialcraft5.registry.ECGuns;
import com.mojang.blaze3d.systems.RenderSystem;
import com.mojang.blaze3d.vertex.VertexConsumer;
import net.minecraft.client.DeltaTracker;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.client.player.LocalPlayer;
import net.minecraft.client.renderer.RenderType;
import net.minecraft.sounds.SoundSource;
import net.minecraft.util.Mth;
import net.minecraft.util.RandomSource;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;
import net.neoforged.api.distmarker.Dist;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.client.event.ClientPlayerNetworkEvent;
import net.neoforged.neoforge.client.event.ClientTickEvent;
import net.neoforged.neoforge.event.level.LevelEvent;
import net.neoforged.bus.api.SubscribeEvent;
import org.joml.Matrix4f;

import java.util.ArrayDeque;
import java.util.Deque;
import java.util.HashMap;
import java.util.Map;

// 第一人称的被打者自己看不到身上那一套：镜头在身体里，电弧会糊脸。
// 闪烁安全：服务端同一目标至多 10 刻一次，这里同一实体至少隔 MIN_GAP_TICKS 刻（包挤在一起也一样），任何位置每秒不超过 3 次；不做白闪、不整屏铺色。
// 打开原版「隐藏闪电闪烁」时晕影只有三分之一浓、升起放慢。
@EventBusSubscriber(modid = EssentialCraft5.MODID, value = Dist.CLIENT)
public final class MatrixHitEffects {

    public static final int MIN_GAP_TICKS = 7;
    public static final int MAX_BURSTS_PER_SECOND = 8;
    static final int RISE_TICKS = 2;
    static final int REDUCED_RISE_TICKS = 5;
    static final int HOLD_TICKS = 1;
    static final int FALL_TICKS = 10;
    private static final float[] PEAK_ALPHA = {0.30F, 0.35F, 0.40F};
    private static final float REDUCED_FACTOR = 1F / 3F;
    private static final float BAND = 0.2F;
    // 研究手册的 MRU 品红（CodexTheme.MRU_MAGENTA #F050F0）
    private static final float VIGNETTE_R = 0xF0 / 255F;
    private static final float VIGNETTE_G = 0x50 / 255F;
    private static final float VIGNETTE_B = 0xF0 / 255F;
    /** HUD 覆盖层的深度（原版暗角、霜冻覆盖层都画在 −90） */
    private static final float OVERLAY_Z = -90F;

    private static int ticks;
    private static final Map<Integer, Integer> LAST_BY_ENTITY = new HashMap<>();
    private static final Deque<Integer> RECENT_BURSTS = new ArrayDeque<>();
    private static int flashStart = Integer.MIN_VALUE / 2;
    private static int flashIntensity = 1;
    private static int previousStart = Integer.MIN_VALUE / 2;
    private static int previousIntensity = 1;

    private MatrixHitEffects() {
    }

    public static void onPacket(int entityId, int intensity) {
        ClientLevel level = Minecraft.getInstance().level;
        if (level == null) {
            return;
        }
        Entity entity = level.getEntity(entityId);
        if (entity != null) {
            play(entity, intensity);
        }
    }

    public static void play(Entity entity, int intensity) {
        Minecraft minecraft = Minecraft.getInstance();
        if (!(entity.level() instanceof ClientLevel level)) {
            return;
        }
        int strength = Mth.clamp(intensity, 1, 3);
        Integer last = LAST_BY_ENTITY.get(entity.getId());
        if (last != null && ticks - last >= 0 && ticks - last < MIN_GAP_TICKS) {
            return;
        }
        if (LAST_BY_ENTITY.size() > 256) {
            LAST_BY_ENTITY.values().removeIf(at -> ticks - at < 0 || ticks - at >= MIN_GAP_TICKS);
        }
        LAST_BY_ENTITY.put(entity.getId(), ticks);
        LocalPlayer self = minecraft.player;
        boolean isSelf = entity == self;
        if (isSelf) {
            flash(strength);
        }
        boolean insideBody = isSelf && minecraft.options.getCameraType().isFirstPerson() && minecraft.getCameraEntity() == self;
        boolean shown = !insideBody && acquireBurst();
        if (shown) {
            burst(level, entity, strength);
        }
        if (!shown && !isSelf) {
            return;     // 全局上限挤掉的连声音也不放（一排人同时挨打时不刷屏）
        }
        AABB box = entity.getBoundingBox();
        level.playLocalSound(entity.getX(), box.minY + box.getYsize() * 0.6D, entity.getZ(), ECGuns.MATRIX_DAMAGE.get(), SoundSource.PLAYERS,
                isSelf ? 0.7F : 0.5F + 0.1F * strength, 1.2F + level.random.nextFloat() * 0.25F - 0.1F * (strength - 1), false);
    }

    public static void flashSelf(int intensity) {
        flash(Mth.clamp(intensity, 1, 3));
    }

    private static void flash(int intensity) {
        previousStart = flashStart;
        previousIntensity = flashIntensity;
        flashStart = ticks;
        flashIntensity = intensity;
    }

    private static boolean acquireBurst() {
        while (!RECENT_BURSTS.isEmpty() && ticks - RECENT_BURSTS.peekFirst() >= 20) {
            RECENT_BURSTS.pollFirst();
        }
        if (RECENT_BURSTS.size() >= MAX_BURSTS_PER_SECOND) {
            return false;
        }
        RECENT_BURSTS.addLast(ticks);
        return true;
    }

    private static void burst(ClientLevel level, Entity entity, int strength) {
        RandomSource random = level.random;
        AABB box = entity.getBoundingBox();
        double width = box.getXsize();
        double height = box.getYsize();
        double depth = box.getZsize();
        Vec3 center = box.getCenter();
        int arcs = 1 + strength;
        for (int i = 0; i < arcs; i++) {
            Vec3 start = new Vec3(center.x + (random.nextDouble() - 0.5D) * width * 0.6D,
                    box.minY + height * (0.3D + random.nextDouble() * 0.55D),
                    center.z + (random.nextDouble() - 0.5D) * depth * 0.6D);
            double angle = random.nextDouble() * Math.PI * 2D;
            double reach = 0.45D + random.nextDouble() * 0.35D + 0.1D * strength;
            Vec3 end = start.add(Math.cos(angle) * reach, (random.nextDouble() - 0.35D) * reach, Math.sin(angle) * reach);
            CoilVfx.shortArc(start, end, (i & 1) == 0 ? 10 : 8);
        }
        int count = Vfx.count(6 + 4 * strength, center);
        for (int i = 0; i < count; i++) {
            double x = box.minX + random.nextDouble() * width;
            double y = box.minY + random.nextDouble() * height;
            double z = box.minZ + random.nextDouble() * depth;
            VfxParticles.spawn(x, y, z, (x - center.x) * 0.12D, 0.02D + random.nextDouble() * 0.04D, (z - center.z) * 0.12D,
                    10 + random.nextInt(8), 0.07F, 0.02F, Vfx.argb(VfxPalette.PINK, 0.95F), Vfx.argb(VfxPalette.VIOLET, 0F),
                    VfxMode.DOT, 600, 0.9F, 0F, 0F, 0F);
        }
        VfxPlasma.embers(new Vec3(center.x, box.minY + height * 0.5D, center.z), width * 0.5D, 1 + strength, VfxPlasma.MRU);
    }

    public static void renderVignette(GuiGraphics graphics, DeltaTracker delta) {
        float partialTick = delta.getGameTimeDeltaPartialTick(false);
        int width = graphics.guiWidth();
        int height = graphics.guiHeight();
        boolean reduced = Minecraft.getInstance().options.hideLightningFlash().get();
        float alpha = Math.max(vignetteAlpha(ticks - flashStart + partialTick, flashIntensity, reduced),
                vignetteAlpha(ticks - previousStart + partialTick, previousIntensity, reduced));
        if (alpha <= 0.004F) {
            return;
        }
        RenderSystem.enableBlend();
        RenderSystem.defaultBlendFunc();
        RenderSystem.disableDepthTest();
        RenderSystem.setShaderColor(1F, 1F, 1F, 1F);
        float t = Math.min(width, height) * BAND;
        float w = width;
        float h = height;
        Matrix4f pose = graphics.pose().last().pose();
        VertexConsumer buffer = graphics.bufferSource().getBuffer(RenderType.gui());
        // 四条梯形带（外沿不透明度 alpha、内沿 0），在对角线上接缝；顶点顺序和 GuiGraphics.fill 同一个绕向
        band(buffer, pose, 0F, 0F, alpha, t, t, 0F, w - t, t, 0F, w, 0F, alpha);
        band(buffer, pose, 0F, 0F, alpha, 0F, h, alpha, t, h - t, 0F, t, t, 0F);
        band(buffer, pose, t, h - t, 0F, 0F, h, alpha, w, h, alpha, w - t, h - t, 0F);
        band(buffer, pose, w - t, t, 0F, w - t, h - t, 0F, w, h, alpha, w, 0F, alpha);
        graphics.flush();
    }

    // 画在 OVERLAY_Z：RenderType.gui() 会写深度，画在 0 的话之后在 −90 画的快捷栏、血条会被这几块四边形挡掉，连全透明的内沿也算
    private static void band(VertexConsumer buffer, Matrix4f pose, float x0, float y0, float a0, float x1, float y1, float a1,
                             float x2, float y2, float a2, float x3, float y3, float a3) {
        buffer.addVertex(pose, x0, y0, OVERLAY_Z).setColor(VIGNETTE_R, VIGNETTE_G, VIGNETTE_B, a0);
        buffer.addVertex(pose, x1, y1, OVERLAY_Z).setColor(VIGNETTE_R, VIGNETTE_G, VIGNETTE_B, a1);
        buffer.addVertex(pose, x2, y2, OVERLAY_Z).setColor(VIGNETTE_R, VIGNETTE_G, VIGNETTE_B, a2);
        buffer.addVertex(pose, x3, y3, OVERLAY_Z).setColor(VIGNETTE_R, VIGNETTE_G, VIGNETTE_B, a3);
    }

    static float vignetteAlpha(float t, int intensity, boolean reduced) {
        int rise = reduced ? REDUCED_RISE_TICKS : RISE_TICKS;
        if (t < 0F || t >= rise + HOLD_TICKS + FALL_TICKS) {
            return 0F;
        }
        float peak = PEAK_ALPHA[Mth.clamp(intensity, 1, 3) - 1] * (reduced ? REDUCED_FACTOR : 1F);
        if (t < rise) {
            return peak * t / rise;
        }
        if (t < rise + HOLD_TICKS) {
            return peak;
        }
        float left = 1F - (t - rise - HOLD_TICKS) / FALL_TICKS;
        return peak * left * left;
    }

    @SubscribeEvent
    public static void onMatrixHitClientTick(ClientTickEvent.Post event) {
        if (!Minecraft.getInstance().isPaused()) {
            ticks++;
        }
    }

    @SubscribeEvent
    public static void onMatrixHitLevelUnload(LevelEvent.Unload event) {
        if (event.getLevel().isClientSide()) {
            reset();
        }
    }

    @SubscribeEvent
    public static void onMatrixHitLoggingOut(ClientPlayerNetworkEvent.LoggingOut event) {
        reset();
    }

    private static void reset() {
        LAST_BY_ENTITY.clear();
        RECENT_BURSTS.clear();
        flashStart = Integer.MIN_VALUE / 2;
        previousStart = Integer.MIN_VALUE / 2;
    }
}
