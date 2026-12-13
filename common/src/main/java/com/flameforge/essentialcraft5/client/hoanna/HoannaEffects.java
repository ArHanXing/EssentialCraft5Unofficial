package com.flameforge.essentialcraft5.client.hoanna;

import com.flameforge.essentialcraft5.hoanna.HoannaVisuals;
import com.flameforge.essentialcraft5.hoanna.event.HoannaEvent;
import com.mojang.blaze3d.vertex.PoseStack;
import net.minecraft.client.Camera;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.client.renderer.DimensionSpecialEffects;
import net.minecraft.world.phys.Vec3;
import net.neoforged.api.distmarker.Dist;
import net.neoforged.api.distmarker.OnlyIn;
import org.joml.Matrix4f;
import org.joml.Vector3f;

import javax.annotation.Nullable;

// 不画云：云高 NaN 时原版和常见的渲染优化模组都直接跳过，不用覆写 renderClouds。
// 光照图在夜视和伽马之前压暗，火把、夜视药水、亮度滑块照常有效；不覆写 renderSnowAndRain、tickRain，昼夜和天气跟主世界，同原作。
@OnlyIn(Dist.CLIENT)
public final class HoannaEffects extends DimensionSpecialEffects {

    private final float[] sunrise = new float[4];
    private float lightmapDarkness;

    public HoannaEffects() {
        super(HoannaVisuals.CLOUD_HEIGHT, true, SkyType.NORMAL, false, false);
    }

    @Override
    public Vec3 getBrightnessDependentFogColor(Vec3 color, float brightness) {
        return color.multiply(HoannaVisuals.fogBrightnessFactor(0, brightness), HoannaVisuals.fogBrightnessFactor(1, brightness),
                HoannaVisuals.fogBrightnessFactor(2, brightness));
    }

    @Override
    public boolean isFoggyAt(int x, int z) {
        return false;
    }

    @Nullable
    @Override
    public float[] getSunriseColor(float timeOfDay, float partialTick) {
        return HoannaVisuals.sunrise(timeOfDay, sunrise);
    }

    @Override
    public boolean renderSky(ClientLevel level, int ticks, float partialTick, Matrix4f modelViewMatrix, Camera camera, Matrix4f projectionMatrix,
                             boolean isFoggy, Runnable setupFog) {
        // 照原版 LevelRenderer.renderSky：镜头转向在 modelViewMatrix 里
        PoseStack poseStack = new PoseStack();
        poseStack.mulPose(modelViewMatrix);
        HoannaSkyRenderer.render(this, level, partialTick, poseStack, camera, projectionMatrix, isFoggy, setupFog);
        return true;
    }

    @Override
    public void adjustLightmapColors(ClientLevel level, float partialTicks, float skyDarken, float blockLightRedFlicker, float skyLight,
                                     int pixelX, int pixelY, Vector3f colors) {
        if (pixelX == 0 && pixelY == 0) {
            // LightTexture 的循环是 sky（外层）× block（内层），(0, 0) 是每次更新的第一格
            lightmapDarkness = HoannaClientEvents.fade(HoannaEvent.DARKNESS, partialTicks);
        }
        float darkness = lightmapDarkness;
        if (darkness > 0F) {
            colors.mul(HoannaVisuals.lightmapFactor(darkness, pixelX));
        }
    }
}
