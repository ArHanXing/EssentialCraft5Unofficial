package com.flameforge.essentialcraft5.client.hoanna;

import com.flameforge.essentialcraft5.EssentialCraft5;
import com.flameforge.essentialcraft5.hoanna.HoannaClientConfig;
import com.flameforge.essentialcraft5.hoanna.HoannaVisuals;
import com.flameforge.essentialcraft5.hoanna.event.HoannaEvent;
import com.mojang.blaze3d.vertex.DefaultVertexFormat;
import com.mojang.blaze3d.vertex.VertexConsumer;
import com.mojang.blaze3d.vertex.VertexFormat;
import net.minecraft.client.Camera;
import net.minecraft.client.Minecraft;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.RenderType;
import net.minecraft.core.BlockPos;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.util.Mth;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.level.LightLayer;
import net.minecraft.world.phys.Vec3;
import net.minecraftforge.api.distmarker.Dist;
import net.minecraftforge.client.event.ClientPlayerNetworkEvent;
import net.minecraftforge.client.event.RenderLevelStageEvent;
import net.minecraftforge.event.TickEvent;
import net.minecraftforge.event.entity.EntityJoinLevelEvent;
import net.minecraftforge.event.entity.EntityLeaveLevelEvent;
import net.minecraftforge.event.level.LevelEvent;
import net.minecraftforge.eventbus.api.EventPriority;
import net.minecraftforge.eventbus.api.SubscribeEvent;
import net.minecraftforge.fml.common.Mod;
import net.minecraftforge.registries.ForgeRegistries;
import org.joml.Matrix4f;
import org.joml.Vector3f;

import javax.annotation.Nullable;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;

// 按注册名认毒雾、自己画雾团，不用粒子：粒子着色器 alpha < 0.1 丢弃，会把软边切成硬圈。
// position_color 不吃雾：镜头实体有失明、黑暗时按效果强度整体压淡，完全遮住整帧不画，不然一片黑雾里毒雾还亮着。
// 离镜头 3.5 格内淡出，镜头永远不会埋进整屏雾团；顶点直接按视图矩阵变换、复用向量，不分配。
// 刷怪蛋、指令放的毒雾在任何维度都能出现，雾团照画；雾色和拉近地形雾只在海纳尔。
@Mod.EventBusSubscriber(modid = EssentialCraft5.MODID, value = Dist.CLIENT)
public final class FumeHazeRenderer {

    public static final ResourceLocation POISON_FUME_ID = EssentialCraft5.id("poison_fume");
    // 防异常情况下集合无限长；正常每名玩家附近不超过 24 只
    private static final int MAX_TRACKED = 512;
    private static final int MAX_DRAWN = 64;
    private static final int FAN_SEGMENTS = 8;
    private static final float NEARBY_RATE = 0.075F;
    // 多看 4 格，算上雾团的漂移和半径
    private static final float PICK_RANGE = HoannaVisuals.FUME_FAR_END + 4F;

    private static final List<Entity> TRACKED = new ArrayList<>();
    private static final Entity[] CHOSEN = new Entity[MAX_DRAWN];
    private static final float[] CHOSEN_LIGHT = new float[MAX_DRAWN];
    private static final float[] CHOSEN_DIST = new float[MAX_DRAWN];
    private static int chosenCount;
    private static float nearbyPrev;
    private static float nearbyNow;
    private static final float[] FAN_COS = new float[FAN_SEGMENTS + 1];
    private static final float[] FAN_SIN = new float[FAN_SEGMENTS + 1];
    private static final Vector3f TMP = new Vector3f();
    private static final BlockPos.MutableBlockPos POS = new BlockPos.MutableBlockPos();

    @Nullable
    private static EntityType<?> fumeType;
    private static boolean fumeTypeResolved;

    static {
        for (int i = 0; i <= FAN_SEGMENTS; i++) {
            float angle = i * (float) Math.PI * 2F / FAN_SEGMENTS;
            FAN_COS[i] = Mth.cos(angle);
            FAN_SIN[i] = Mth.sin(angle);
        }
    }

    private FumeHazeRenderer() {
    }

    public static float nearby(float partialTick) {
        return Mth.lerp(partialTick, nearbyPrev, nearbyNow);
    }

    public static int trackedCount() {
        return TRACKED.size();
    }

    @Nullable
    private static EntityType<?> fumeType() {
        if (!fumeTypeResolved) {
            fumeTypeResolved = true;
            fumeType = ForgeRegistries.ENTITY_TYPES.containsKey(POISON_FUME_ID) ? ForgeRegistries.ENTITY_TYPES.getValue(POISON_FUME_ID) : null;
        }
        return fumeType;
    }

    @SubscribeEvent(priority = EventPriority.LOWEST)
    public static void onFumeHazeJoin(EntityJoinLevelEvent event) {
        Entity entity = event.getEntity();
        EntityType<?> type = fumeType();
        if (type == null || !event.getLevel().isClientSide() || entity.getType() != type) {
            return;
        }
        if (TRACKED.size() < MAX_TRACKED && !TRACKED.contains(entity)) {
            TRACKED.add(entity);
        }
    }

    @SubscribeEvent
    public static void onFumeHazeLeave(EntityLeaveLevelEvent event) {
        if (event.getLevel().isClientSide() && !TRACKED.isEmpty()) {
            TRACKED.remove(event.getEntity());
        }
    }

    @SubscribeEvent
    public static void onFumeHazeLevelUnload(LevelEvent.Unload event) {
        if (event.getLevel().isClientSide()) {
            reset();
        }
    }

    @SubscribeEvent
    public static void onFumeHazeLoggingOut(ClientPlayerNetworkEvent.LoggingOut event) {
        reset();
    }

    private static void reset() {
        TRACKED.clear();
        Arrays.fill(CHOSEN, null);
        chosenCount = 0;
        nearbyPrev = nearbyNow = 0F;
    }

    @SubscribeEvent
    public static void onFumeHazeClientTick(TickEvent.ClientTickEvent event) {
        if (event.phase != TickEvent.Phase.END) {
            return;
        }
        Minecraft minecraft = Minecraft.getInstance();
        ClientLevel level = minecraft.level;
        if (level == null) {
            if (!TRACKED.isEmpty() || chosenCount > 0) {
                reset();
            }
            return;
        }
        if (minecraft.isPaused()) {
            return;
        }
        nearbyPrev = nearbyNow;
        if (TRACKED.isEmpty()) {
            chosenCount = 0;
            nearbyNow = HoannaVisuals.approach(nearbyNow, 0F, NEARBY_RATE);
            return;
        }
        for (int i = TRACKED.size() - 1; i >= 0; i--) {
            Entity entity = TRACKED.get(i);
            if (entity.isRemoved() || entity.level() != level) {
                TRACKED.remove(i);
            }
        }
        Vec3 camera = minecraft.gameRenderer.getMainCamera().getPosition();
        int limit = Math.min(MAX_DRAWN, HoannaClientConfig.fumeHazeMax());
        float target = 0F;
        chosenCount = 0;
        float darkness = HoannaClientEvents.fade(HoannaEvent.DARKNESS, 0F);
        for (Entity entity : TRACKED) {
            double dx = entity.getX() - camera.x;
            double dy = entity.getY() + 2D - camera.y;
            double dz = entity.getZ() - camera.z;
            float distance = (float) Math.sqrt(dx * dx + dy * dy + dz * dz);
            target += HoannaVisuals.fumeNearbyWeight(distance);
            if (limit > 0 && distance < PICK_RANGE) {
                insertNearest(entity, distance, limit);
            }
        }
        nearbyNow = HoannaVisuals.approach(nearbyNow, HoannaVisuals.clamp01(target), NEARBY_RATE);
        for (int i = 0; i < chosenCount; i++) {
            CHOSEN_LIGHT[i] = sampleLight(level, CHOSEN[i], darkness);
        }
        for (int i = chosenCount; i < MAX_DRAWN && CHOSEN[i] != null; i++) {
            CHOSEN[i] = null;
        }
    }

    private static void insertNearest(Entity entity, float distance, int limit) {
        int at = chosenCount;
        while (at > 0 && CHOSEN_DIST[at - 1] > distance) {
            at--;
        }
        if (at >= limit) {
            return;
        }
        int last = Math.min(chosenCount, limit - 1);
        for (int i = last; i > at; i--) {
            CHOSEN[i] = CHOSEN[i - 1];
            CHOSEN_DIST[i] = CHOSEN_DIST[i - 1];
        }
        CHOSEN[at] = entity;
        CHOSEN_DIST[at] = distance;
        chosenCount = Math.min(chosenCount + 1, limit);
    }

    private static float sampleLight(ClientLevel level, Entity entity, float darkness) {
        POS.set(entity.getBlockX(), entity.getBlockY() + 2, entity.getBlockZ());
        float sky = Math.max(0, level.getBrightness(LightLayer.SKY, POS) - level.getSkyDarken()) / 15F;
        float block = level.getBrightness(LightLayer.BLOCK, POS) / 15F;
        sky *= Mth.lerp(darkness, 1F, HoannaVisuals.DARK_SKY_LIGHT);
        block *= Mth.lerp(darkness, 1F, HoannaVisuals.DARK_BLOCK_LIGHT);
        return Math.max(sky, block);
    }

    @SubscribeEvent
    public static void onFumeHazeRenderLevel(RenderLevelStageEvent event) {
        if (event.getStage() != RenderLevelStageEvent.Stage.AFTER_PARTICLES || chosenCount == 0) {
            return;
        }
        Minecraft minecraft = Minecraft.getInstance();
        ClientLevel level = minecraft.level;
        if (level == null) {
            return;
        }
        Camera camera = event.getCamera();
        float partialTick = event.getPartialTick();
        // 雾团不吃雾：失明 / 黑暗把四周压成黑雾时跟着淡掉，完全遮住就不画
        float visibility = HoannaVisuals.fumeHazeVisibility(HoannaVisuals.visionBlocked(camera.getEntity(), partialTick));
        if (visibility <= 0F) {
            return;
        }
        Vec3 cam = camera.getPosition();
        Vector3f left = camera.getLeftVector();
        Vector3f up = camera.getUpVector();
        Matrix4f pose = event.getPoseStack().last().pose();
        double seconds = (level.getGameTime() + (double) partialTick) / 20D;
        MultiBufferSource.BufferSource buffers = minecraft.renderBuffers().bufferSource();
        VertexConsumer consumer = null;
        float baseR = HoannaVisuals.red(HoannaVisuals.FUME_HAZE_COLOR);
        float baseG = HoannaVisuals.green(HoannaVisuals.FUME_HAZE_COLOR);
        float baseB = HoannaVisuals.blue(HoannaVisuals.FUME_HAZE_COLOR);
        for (int i = 0; i < chosenCount; i++) {
            Entity entity = CHOSEN[i];
            if (entity == null || entity.isRemoved()) {
                continue;
            }
            float light = CHOSEN_LIGHT[i];
            float shade = HoannaVisuals.fumeHazeShade(light);
            double ex = Mth.lerp(partialTick, entity.xo, entity.getX());
            double ey = Mth.lerp(partialTick, entity.yo, entity.getY()) + 2D;
            double ez = Mth.lerp(partialTick, entity.zo, entity.getZ());
            for (int k = 0; k < HoannaVisuals.FUME_PUFFS; k++) {
                double s = entity.getId() * 1.7D + k * 2.1D;
                double cx = ex + 1.2D * Math.sin(seconds / 7.3D + s) - cam.x;
                double cy = ey + 0.5D * Math.sin(seconds / 9.1D + s) - cam.y;
                double cz = ez + 1.2D * Math.cos(seconds / 8.2D + s) - cam.z;
                float distance = (float) Math.sqrt(cx * cx + cy * cy + cz * cz);
                float alpha = HoannaVisuals.fumeHazeAlpha(light, distance) * visibility;
                if (alpha < 0.004F) {
                    continue;
                }
                if (consumer == null) {
                    consumer = buffers.getBuffer(FumeRenderType.HAZE);
                }
                float radius = HoannaVisuals.FUME_PUFF_MIN_RADIUS
                        + (HoannaVisuals.FUME_PUFF_MAX_RADIUS - HoannaVisuals.FUME_PUFF_MIN_RADIUS) * k / (HoannaVisuals.FUME_PUFFS - 1F);
                puff(consumer, pose, (float) cx, (float) cy, (float) cz, radius, left, up, baseR * shade, baseG * shade, baseB * shade, alpha);
            }
        }
        if (consumer != null) {
            buffers.endBatch(FumeRenderType.HAZE);
        }
    }

    private static void puff(VertexConsumer consumer, Matrix4f pose, float cx, float cy, float cz, float radius, Vector3f left, Vector3f up,
                             float r, float g, float b, float alpha) {
        for (int i = 0; i < FAN_SEGMENTS; i++) {
            vertex(consumer, pose, cx, cy, cz, r, g, b, alpha);
            rim(consumer, pose, cx, cy, cz, radius, left, up, i, r, g, b);
            rim(consumer, pose, cx, cy, cz, radius, left, up, i + 1, r, g, b);
        }
    }

    private static void rim(VertexConsumer consumer, Matrix4f pose, float cx, float cy, float cz, float radius, Vector3f left, Vector3f up, int i,
                            float r, float g, float b) {
        float c = FAN_COS[i] * radius;
        float s = FAN_SIN[i] * radius;
        vertex(consumer, pose, cx + c * left.x() + s * up.x(), cy + c * left.y() + s * up.y(), cz + c * left.z() + s * up.z(), r, g, b, 0F);
    }

    private static void vertex(VertexConsumer consumer, Matrix4f pose, float x, float y, float z, float r, float g, float b, float a) {
        pose.transformPosition(x, y, z, TMP);
        consumer.vertex(TMP.x(), TMP.y(), TMP.z()).color(r, g, b, a).endVertex();
    }

    private static final class FumeRenderType extends RenderType {

        static final RenderType HAZE = create(EssentialCraft5.MODID + ":fume_haze",
                DefaultVertexFormat.POSITION_COLOR, VertexFormat.Mode.TRIANGLES, 4096, false, false,
                RenderType.CompositeState.builder()
                        .setShaderState(POSITION_COLOR_SHADER)
                        .setTransparencyState(TRANSLUCENT_TRANSPARENCY)
                        .setCullState(NO_CULL)
                        .setWriteMaskState(COLOR_WRITE)
                        .createCompositeState(false));

        private FumeRenderType(String name, VertexFormat format, VertexFormat.Mode mode, int bufferSize,
                               boolean affectsCrumbling, boolean sortOnUpload, Runnable setup, Runnable clear) {
            super(name, format, mode, bufferSize, affectsCrumbling, sortOnUpload, setup, clear);
        }
    }
}
