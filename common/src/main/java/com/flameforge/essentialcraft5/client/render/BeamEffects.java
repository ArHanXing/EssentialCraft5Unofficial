package com.flameforge.essentialcraft5.client.render;

import com.flameforge.essentialcraft5.EssentialCraft5;
import com.mojang.blaze3d.vertex.DefaultVertexFormat;
import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.VertexConsumer;
import com.mojang.blaze3d.vertex.VertexFormat;
import net.minecraft.client.Minecraft;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.client.renderer.GameRenderer;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.RenderType;
import net.minecraft.client.renderer.culling.Frustum;
import net.minecraft.resources.ResourceKey;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.util.Mth;
import net.minecraft.world.level.Level;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;
import net.neoforged.api.distmarker.Dist;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.client.event.ClientPlayerNetworkEvent;
import net.neoforged.neoforge.client.event.ClientTickEvent;
import net.neoforged.neoforge.client.event.RenderLevelStageEvent;
import net.neoforged.neoforge.event.level.LevelEvent;
import net.neoforged.bus.api.SubscribeEvent;
import org.joml.Matrix4f;

import java.util.ArrayDeque;
import java.util.Deque;

// 镜头不能在管子里：两面都画、加色，镜头在管口或管子里时整屏会被染成透镜色，加特林几十道叠起来接近饱和。
// 所以起点由调用方让开、开头渐显、镜头离光束太近时变淡直到不画；开镜时自己的光束起点收成锥形，放大后仍是细线。
// 顶点相对镜头算，双精度减完再转 float，远离原点也不抖。
@EventBusSubscriber(modid = EssentialCraft5.MODID, value = Dist.CLIENT)
public final class BeamEffects {

    public static final int MAX_BEAMS = 256;
    // 原作射线实体 60 刻消失
    public static final int LIFETIME = 60;
    public static final double MAX_SPAWN_DISTANCE = 64D;
    public static final double MAX_RENDER_DISTANCE = 96D;
    // 原作 0.75 × size，size = 0.1 × (1 + age / 60)
    public static final float BASE_RADIUS = 0.075F;
    private static final int SIDES = 8;
    private static final float TEXTURE_LENGTH = 32F;
    // 最粗时半径 0.15，留出余量
    static final double NEAR_FADE_INNER = 0.2D;
    static final double NEAR_FADE_OUTER = 0.6D;
    private static final ResourceLocation TEXTURE = EssentialCraft5.id("textures/special/mru_beam.png");

    // 照原作 RenderMRURay
    private static final float[][] COLORS = {
            {0F, 1F, 1F},
            {1F, 0F, 0F},
            {0F, 0F, 1F},
            {1F, 0F, 1F},
            {0.3F, 0.3F, 0.3F}};

    private static final class Beam {
        final ResourceKey<Level> dimension;
        final Vec3 from;
        final Vec3 to;
        final int balance;
        final float fadeIn;
        final float taperSlope;
        final float taperOffset;
        final AABB bounds;
        int age;

        Beam(ResourceKey<Level> dimension, Vec3 from, Vec3 to, int balance, float fadeIn, float taperSlope, float taperOffset) {
            this.dimension = dimension;
            this.from = from;
            this.to = to;
            this.balance = balance;
            this.fadeIn = fadeIn;
            this.taperSlope = taperSlope;
            this.taperOffset = taperOffset;
            this.bounds = new AABB(from, to).inflate(BASE_RADIUS * 2F);
        }
    }

    private static final Deque<Beam> BEAMS = new ArrayDeque<>();

    private BeamEffects() {
    }

    public static void spawn(Vec3 from, Vec3 to, int balance) {
        spawn(from, to, balance, 0F);
    }

    public static void spawn(Vec3 from, Vec3 to, int balance, float fadeIn) {
        spawn(from, to, balance, fadeIn, 0F, 0F);
    }

    // 开镜时起点就在镜头前，倍率一放大，照常粗细的管子会糊满镜子下半边；
    // taperOffset 取起点离镜头的距离时，锥形那段在屏幕上是一条等宽的细线。
    public static void spawn(Vec3 from, Vec3 to, int balance, float fadeIn, float taperSlope, float taperOffset) {
        Minecraft minecraft = Minecraft.getInstance();
        ClientLevel level = minecraft.level;
        if (level == null || from.distanceToSqr(to) < 1.0E-6D) {
            return;
        }
        Vec3 camera = minecraft.gameRenderer.getMainCamera().getPosition();
        if (distanceToSegmentSqr(camera, from, to) > MAX_SPAWN_DISTANCE * MAX_SPAWN_DISTANCE) {
            return;
        }
        while (BEAMS.size() >= MAX_BEAMS) {
            BEAMS.pollFirst();
        }
        BEAMS.addLast(new Beam(level.dimension(), from, to, Mth.clamp(balance, 0, COLORS.length - 1), Math.max(0F, fadeIn),
                Math.max(0F, taperSlope), Math.max(0F, taperOffset)));
    }

    public static int count() {
        return BEAMS.size();
    }

    public static void clear() {
        BEAMS.clear();
    }

    static float nearFade(double distanceSqr) {
        if (distanceSqr >= NEAR_FADE_OUTER * NEAR_FADE_OUTER) {
            return 1F;
        }
        return (float) Mth.clamp((Math.sqrt(distanceSqr) - NEAR_FADE_INNER) / (NEAR_FADE_OUTER - NEAR_FADE_INNER), 0D, 1D);
    }

    static double distanceToSegmentSqr(Vec3 point, Vec3 a, Vec3 b) {
        Vec3 ab = b.subtract(a);
        double lengthSqr = ab.lengthSqr();
        double t = lengthSqr <= 0D ? 0D : Mth.clamp(point.subtract(a).dot(ab) / lengthSqr, 0D, 1D);
        return point.distanceToSqr(a.add(ab.scale(t)));
    }

    @SubscribeEvent
    public static void onBeamClientTick(ClientTickEvent.Post event) {
        if (BEAMS.isEmpty() || Minecraft.getInstance().isPaused()) {
            return;
        }
        BEAMS.removeIf(beam -> ++beam.age >= LIFETIME);
    }

    @SubscribeEvent
    public static void onBeamRenderLevel(RenderLevelStageEvent event) {
        if (event.getStage() != RenderLevelStageEvent.Stage.AFTER_PARTICLES || BEAMS.isEmpty()) {
            return;
        }
        Minecraft minecraft = Minecraft.getInstance();
        ClientLevel level = minecraft.level;
        if (level == null) {
            return;
        }
        Vec3 camera = event.getCamera().getPosition();
        float partialTick = event.getPartialTick().getGameTimeDeltaPartialTick(false);
        Frustum frustum = event.getFrustum();
        PoseStack poseStack = event.getPoseStack();
        Matrix4f pose = poseStack.last().pose();
        MultiBufferSource.BufferSource buffers = minecraft.renderBuffers().bufferSource();
        VertexConsumer consumer = null;
        double maxSqr = MAX_RENDER_DISTANCE * MAX_RENDER_DISTANCE;
        for (Beam beam : BEAMS) {
            if (beam.dimension != level.dimension()) {
                continue;
            }
            double distanceSqr = distanceToSegmentSqr(camera, beam.from, beam.to);
            float near = nearFade(distanceSqr);
            if (distanceSqr > maxSqr || near <= 0F || (frustum != null && !frustum.isVisible(beam.bounds))) {
                continue;
            }
            if (consumer == null) {
                consumer = buffers.getBuffer(BeamRenderType.BEAM);
            }
            renderBeam(consumer, pose, camera, beam, partialTick, near);
        }
        if (consumer != null) {
            buffers.endBatch(BeamRenderType.BEAM);
        }
    }

    // 每节里透明度和半径都是线性的，所以按渐显、锥形结束处切成至多三节画，和逐点算一样
    private static void renderBeam(VertexConsumer consumer, Matrix4f pose, Vec3 camera, Beam beam, float partialTick, float near) {
        float age = Math.min(LIFETIME, beam.age + partialTick);
        float alpha = Mth.clamp(1F - age / LIFETIME, 0F, 1F) * near;
        if (alpha <= 0F) {
            return;
        }
        float radius = BASE_RADIUS * (1F + age / LIFETIME);
        float[] color = COLORS[beam.balance];
        Vec3 axis = beam.to.subtract(beam.from);
        double length = axis.length();
        Vec3 direction = axis.scale(1D / length);
        Vec3 helper = Math.abs(direction.y) < 0.99D ? new Vec3(0D, 1D, 0D) : new Vec3(1D, 0D, 0D);
        Vec3 u = direction.cross(helper).normalize();
        Vec3 v = direction.cross(u).normalize();
        Vec3 start = beam.from.subtract(camera);
        double fade = Math.min(beam.fadeIn, length);
        double coneEnd = beam.taperSlope > 0F ? Mth.clamp(radius / beam.taperSlope - beam.taperOffset, 0D, length) : 0D;
        double[] cuts = {0D, Math.min(fade, coneEnd), Math.max(fade, coneEnd), length};
        for (int i = 0; i + 1 < cuts.length; i++) {
            double s0 = cuts[i];
            double s1 = cuts[i + 1];
            if (s1 - s0 <= 1.0E-6D) {
                continue;
            }
            tube(consumer, pose, start.add(direction.scale(s0)), start.add(direction.scale(s1)), u, v,
                    radiusAt(beam, radius, s0), radiusAt(beam, radius, s1), color,
                    alpha * fadeAt(beam, s0), alpha * fadeAt(beam, s1), (float) (s0 / TEXTURE_LENGTH), (float) (s1 / TEXTURE_LENGTH));
        }
    }

    private static float radiusAt(Beam beam, float radius, double s) {
        if (beam.taperSlope <= 0F) {
            return radius;
        }
        return (float) Math.min(radius, beam.taperSlope * (s + beam.taperOffset));
    }

    private static float fadeAt(Beam beam, double s) {
        if (beam.fadeIn <= 1.0E-6F || s >= beam.fadeIn) {
            return 1F;
        }
        return (float) (s / beam.fadeIn);
    }

    private static void tube(VertexConsumer consumer, Matrix4f pose, Vec3 start, Vec3 end, Vec3 u, Vec3 v, float startRadius, float endRadius,
                             float[] color, float startAlpha, float endAlpha, float vStart, float vEnd) {
        for (int i = 0; i < SIDES; i++) {
            double a0 = Math.PI * 2D * i / SIDES;
            double a1 = Math.PI * 2D * (i + 1) / SIDES;
            Vec3 r0 = u.scale(Math.cos(a0)).add(v.scale(Math.sin(a0)));
            Vec3 r1 = u.scale(Math.cos(a1)).add(v.scale(Math.sin(a1)));
            float u0 = (float) i / SIDES;
            float u1 = (float) (i + 1) / SIDES;
            vertex(consumer, pose, start.add(r0.scale(startRadius)), color, startAlpha, u0, vStart);
            vertex(consumer, pose, start.add(r1.scale(startRadius)), color, startAlpha, u1, vStart);
            vertex(consumer, pose, end.add(r1.scale(endRadius)), color, endAlpha, u1, vEnd);
            vertex(consumer, pose, end.add(r0.scale(endRadius)), color, endAlpha, u0, vEnd);
        }
    }

    private static void vertex(VertexConsumer consumer, Matrix4f pose, Vec3 at, float[] color, float alpha, float u, float v) {
        consumer.addVertex(pose, (float) at.x, (float) at.y, (float) at.z).setColor(color[0], color[1], color[2], alpha).setUv(u, v);
    }

    @SubscribeEvent
    public static void onBeamLevelUnload(LevelEvent.Unload event) {
        if (event.getLevel().isClientSide()) {
            BEAMS.clear();
        }
    }

    @SubscribeEvent
    public static void onBeamLoggingOut(ClientPlayerNetworkEvent.LoggingOut event) {
        BEAMS.clear();
    }

    /** 继承 RenderType 只是为了用 RenderStateShard 里 protected 的状态常量 */
    private static final class BeamRenderType extends RenderType {

        static final RenderType BEAM = create(EssentialCraft5.MODID + ":gun_beam",
                DefaultVertexFormat.POSITION_TEX_COLOR, VertexFormat.Mode.QUADS, 256, false, false,
                RenderType.CompositeState.builder()
                        .setShaderState(new ShaderStateShard(GameRenderer::getPositionTexColorShader))
                        .setTextureState(new TextureStateShard(TEXTURE, false, false))
                        .setTransparencyState(LIGHTNING_TRANSPARENCY)
                        .setCullState(NO_CULL)
                        .setWriteMaskState(COLOR_WRITE)
                        .createCompositeState(false));

        private BeamRenderType(String name, VertexFormat format, VertexFormat.Mode mode, int bufferSize,
                               boolean affectsCrumbling, boolean sortOnUpload, Runnable setup, Runnable clear) {
            super(name, format, mode, bufferSize, affectsCrumbling, sortOnUpload, setup, clear);
        }
    }
}
