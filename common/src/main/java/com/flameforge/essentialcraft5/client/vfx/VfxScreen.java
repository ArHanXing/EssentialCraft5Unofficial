package com.flameforge.essentialcraft5.client.vfx;

import com.flameforge.essentialcraft5.EssentialCraft5;
import com.flameforge.essentialcraft5.client.boss.BossFxClientConfig;
import com.mojang.blaze3d.pipeline.RenderTarget;
import com.mojang.blaze3d.pipeline.TextureTarget;
import com.mojang.blaze3d.platform.GlStateManager;
import com.mojang.blaze3d.systems.RenderSystem;
import com.mojang.blaze3d.vertex.VertexConsumer;
import net.minecraft.client.Camera;
import net.minecraft.client.DeltaTracker;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.util.Mth;
import net.minecraft.util.RandomSource;
import net.minecraft.world.phys.Vec3;
import net.neoforged.api.distmarker.Dist;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.client.event.RegisterGuiLayersEvent;
import net.neoforged.bus.api.SubscribeEvent;
import org.jetbrains.annotations.Nullable;
import org.joml.Matrix4f;
import org.joml.Vector3f;
import org.joml.Vector4f;
import org.lwjgl.opengl.GL11;
import org.lwjgl.opengl.GL30;

// 闪光、冲击帧的护眼规矩同首领画面（BossFxRules）：峰值有上限、全局有最短间隔，乘原版屏幕扭曲效果滑块，
// 开了隐藏闪电闪烁时峰值只剩 1/3，客户端配置 screen_effects 关掉就不画。
// 冲击帧、速度线在世界阶段画成镜头前不测深度的面片，F1 藏了 HUD 也照样有；稳妥画法下不画，光影包接管世界阶段的着色，贴脸面片的表现说不准。
// 都按游戏刻计时，离线逐帧录制时也对得上。
public final class VfxScreen {

    public static final float MAX_FLASH = 0.3F;
    public static final int FLASH_INTERVAL = 40;
    public static final float MAX_IMPACT = 0.5F;
    public static final int IMPACT_INTERVAL = 16;
    private static final int IMPACT_FADE = 7;
    private static final int SPEED_TICKS = 6;
    private static final int SPEED_LINES = 40;
    // 带一点源质紫：纯黑压下去发灰
    private static final int IMPACT_SHADE = 0x06030C;

    private static float impactPeak;
    private static int impactAge = Integer.MAX_VALUE / 2;
    private static long lastImpactTick = Long.MIN_VALUE / 2;

    private static float speedPeak;
    private static int speedAge = Integer.MAX_VALUE / 2;
    private static int speedColor = 0xFFFFFF;
    private static int speedSeed;
    private static Vec3 speedAt = Vec3.ZERO;
    // 要比近裁剪面远一点
    private static final float SCREEN_DEPTH = 0.2F;
    private static final Vector4f CLIP = new Vector4f();

    @Nullable
    private static TextureTarget scene;
    private static int flashColor;
    private static float flashPeak;
    private static int flashTicks;
    private static int flashAge;
    private static long lastFlashTick = Long.MIN_VALUE / 2;

    private VfxScreen() {
    }

    // 只在渲染线程调
    static void captureScene() {
        RenderTarget main = Minecraft.getInstance().getMainRenderTarget();
        if (scene == null || scene.width != main.width || scene.height != main.height) {
            if (scene != null) {
                scene.destroyBuffers();
            }
            scene = new TextureTarget(main.width, main.height, false, Minecraft.ON_OSX);
            scene.setFilterMode(GL11.GL_LINEAR);
        }
        GlStateManager._glBindFramebuffer(GL30.GL_READ_FRAMEBUFFER, main.frameBufferId);
        GlStateManager._glBindFramebuffer(GL30.GL_DRAW_FRAMEBUFFER, scene.frameBufferId);
        GlStateManager._glBlitFrameBuffer(0, 0, main.width, main.height, 0, 0, scene.width, scene.height, GL11.GL_COLOR_BUFFER_BIT, GL11.GL_NEAREST);
        main.bindWrite(false);
    }

    static int sceneTextureId() {
        return scene == null ? 0 : scene.getColorTextureId();
    }

    public static void flash(int rgb, float peak, int ticks) {
        Minecraft mc = Minecraft.getInstance();
        if (mc.level == null || !BossFxClientConfig.screenEffects()) {
            return;
        }
        long now = mc.level.getGameTime();
        if (now - lastFlashTick < FLASH_INTERVAL) {
            return;
        }
        lastFlashTick = now;
        flashColor = rgb;
        flashPeak = Math.min(MAX_FLASH, peak);
        flashTicks = Math.max(1, ticks);
        flashAge = 0;
    }

    static void tick() {
        if (flashAge < flashTicks) {
            flashAge++;
        }
        if (impactAge <= IMPACT_FADE + 2) {
            impactAge++;
        }
        if (speedAge <= SPEED_TICKS) {
            speedAge++;
        }
    }

    static void clear() {
        flashAge = flashTicks = 0;
        lastFlashTick = Long.MIN_VALUE / 2;
        impactAge = speedAge = Integer.MAX_VALUE / 2;
        lastImpactTick = Long.MIN_VALUE / 2;
    }

    public static void impact(float strength) {
        Minecraft mc = Minecraft.getInstance();
        if (mc.level == null || strength <= 0.05F || !BossFxClientConfig.screenEffects()) {
            return;
        }
        long now = mc.level.getGameTime();
        if (now - lastImpactTick < IMPACT_INTERVAL) {
            return;
        }
        lastImpactTick = now;
        impactPeak = Math.min(MAX_IMPACT, strength * MAX_IMPACT);
        impactAge = 0;
    }

    private static float impactAlpha(float partialTick) {
        if (impactAge > IMPACT_FADE + 2 || !BossFxClientConfig.screenEffects()) {
            return 0F;
        }
        // 满峰值留 2 刻：收包、推进刻数的先后不定，起手那一刻常常已经被推过去，留 2 刻保证至少画出 1 刻
        float t = impactAge + partialTick;
        float a;
        if (t < 2F) {
            a = impactPeak;
        } else {
            float f = 1F - Mth.clamp((t - 2F) / IMPACT_FADE, 0F, 1F);
            a = impactPeak * 0.5F * f * f;
        }
        Minecraft mc = Minecraft.getInstance();
        a *= mc.options.screenEffectScale().get().floatValue();
        if (mc.options.hideLightningFlash().get()) {
            a /= 3F;
        }
        return a;
    }

    // 世界阶段、特效画之前调；调用方随后单独提交这一批，特效才画在它上面
    static boolean drawImpactShade(MultiBufferSource source, Matrix4f pose, Camera camera, float partialTick) {
        float a = impactAlpha(partialTick);
        if (a <= 0.004F) {
            return false;
        }
        Vector3f f = camera.getLookVector();
        Vector3f l = camera.getLeftVector();
        Vector3f u = camera.getUpVector();
        float d = SCREEN_DEPTH;
        float h = d * 12F;
        int c = Vfx.argb(IMPACT_SHADE, Mth.clamp(a, 0F, 1F));
        VertexConsumer vc = source.getBuffer(VfxRenderTypes.SCREEN_SHADE);
        for (int i = 0; i < 4; i++) {
            float sx = i == 0 || i == 3 ? -1F : 1F;
            float sy = i < 2 ? -1F : 1F;
            vc.addVertex(pose, f.x() * d + (l.x() * sx + u.x() * sy) * h, f.y() * d + (l.y() * sx + u.y() * sy) * h,
                    f.z() * d + (l.z() * sx + u.z() * sy) * h).setColor(c);
        }
        return true;
    }

    public static void speedLines(Vec3 at, int rgb, float strength) {
        Minecraft mc = Minecraft.getInstance();
        if (mc.level == null || strength <= 0.05F || !BossFxClientConfig.screenEffects()) {
            return;
        }
        if (speedAge <= SPEED_TICKS && strength < speedPeak * (1F - speedAge / (float) SPEED_TICKS)) {
            return;
        }
        speedAt = at;
        speedColor = rgb & 0xFFFFFF;
        speedPeak = Mth.clamp(strength, 0F, 1F);
        speedSeed = mc.level.random.nextInt();
        speedAge = 0;
    }

    // 世界阶段、特效都画完以后调
    static boolean drawSpeedLines(MultiBufferSource source, Matrix4f pose, Matrix4f projection, Camera camera, float partialTick) {
        if (speedAge > SPEED_TICKS || !BossFxClientConfig.screenEffects()) {
            return false;
        }
        float t = (speedAge + partialTick) / SPEED_TICKS;
        Minecraft mc = Minecraft.getInstance();
        float a = speedPeak * (float) Math.pow(Math.max(0F, 1F - t), 1.5D) * mc.options.screenEffectScale().get().floatValue();
        if (a <= 0.01F) {
            return false;
        }
        // 屏幕坐标用「屏高 = 2」的各向同性单位（x 乘了宽高比），镜头前 d 格处一个单位 = tanY × d 格
        float tanX = 1F / projection.m00();
        float tanY = 1F / projection.m11();
        float aspect = tanX / tanY;
        Vec3 cam = camera.getPosition();
        CLIP.set((float) (speedAt.x - cam.x), (float) (speedAt.y - cam.y), (float) (speedAt.z - cam.z), 1F);
        pose.transform(CLIP);
        // 世界阶段给的 pose 是单位矩阵，镜头朝向在模型视图矩阵里，投影落点时得补上
        RenderSystem.getModelViewMatrix().transform(CLIP);
        projection.transform(CLIP);
        float cx = 0F;
        float cy = 0F;
        if (CLIP.w > 0.05F) {
            cx = Mth.clamp(CLIP.x / CLIP.w * aspect, -1.25F * aspect, 1.25F * aspect);
            cy = Mth.clamp(CLIP.y / CLIP.w, -1.25F, 1.25F);
        }
        float outer = 2.2F * (float) Math.sqrt(aspect * aspect + 1F) + Math.abs(cx) + Math.abs(cy);
        float px = 2F / Math.max(1, mc.getWindow().getHeight());
        int count = Math.max(12, Math.round(SPEED_LINES * Vfx.detail(speedAt)));
        RandomSource r = RandomSource.create(speedSeed + (speedAge >> 1) * 7919L);
        Vector3f f = camera.getLookVector();
        Vector3f l = camera.getLeftVector();
        Vector3f u = camera.getUpVector();
        float d = SCREEN_DEPTH;
        float k = tanY * d;
        int lr = (speedColor >> 16) & 255;
        int lg = (speedColor >> 8) & 255;
        int lb = speedColor & 255;
        VertexConsumer vc = source.getBuffer(VfxRenderTypes.SCREEN_LINES);
        for (int i = 0; i < count; i++) {
            float ang = (i + r.nextFloat() * 0.8F) * Mth.TWO_PI / count;
            float cos = Mth.cos(ang);
            float sin = Mth.sin(ang);
            float inner = 0.44F + 0.56F * r.nextFloat();
            float half = (1.5F + 3.5F * r.nextFloat()) * px;
            int la = Math.round(255F * Mth.clamp(a * (0.45F + 0.75F * r.nextFloat()), 0F, 1F));
            screenVertex(vc, pose, f, l, u, d, k, cx + cos * inner, cy + sin * inner).setColor(lr, lg, lb, 0);
            screenVertex(vc, pose, f, l, u, d, k, cx + cos * outer - sin * half, cy + sin * outer + cos * half).setColor(lr, lg, lb, la);
            screenVertex(vc, pose, f, l, u, d, k, cx + cos * outer + sin * half, cy + sin * outer - cos * half).setColor(lr, lg, lb, la);
        }
        return true;
    }

    private static VertexConsumer screenVertex(VertexConsumer vc, Matrix4f pose, Vector3f f, Vector3f l, Vector3f u, float d, float k, float x, float y) {
        return vc.addVertex(pose, f.x() * d - l.x() * x * k + u.x() * y * k, f.y() * d - l.y() * x * k + u.y() * y * k,
                f.z() * d - l.z() * x * k + u.z() * y * k);
    }

    private static void renderFlash(GuiGraphics graphics, DeltaTracker delta) {
        if (flashAge >= flashTicks || !BossFxClientConfig.screenEffects()) {
            return;
        }
        Minecraft mc = Minecraft.getInstance();
        float t = (flashAge + delta.getGameTimeDeltaPartialTick(false)) / flashTicks;
        float a = flashPeak * (1F - t) * (1F - t) * mc.options.screenEffectScale().get().floatValue();
        if (mc.options.hideLightningFlash().get()) {
            a /= 3F;
        }
        if (a <= 0.004F) {
            return;
        }
        graphics.fill(0, 0, graphics.guiWidth(), graphics.guiHeight(), Vfx.argb(flashColor, Mth.clamp(a, 0F, 1F)));
    }

    @EventBusSubscriber(modid = EssentialCraft5.MODID, bus = EventBusSubscriber.Bus.MOD, value = Dist.CLIENT)
    public static final class VfxScreenRegistration {

        private VfxScreenRegistration() {
        }

        @SubscribeEvent
        public static void onVfxRegisterOverlays(RegisterGuiLayersEvent event) {
            event.registerBelowAll(EssentialCraft5.id("vfx_flash"), VfxScreen::renderFlash);
        }
    }
}
