package com.flameforge.essentialcraft5.shim.client.extensions;

import com.mojang.blaze3d.vertex.PoseStack;
import net.minecraft.client.Camera;
import net.minecraft.client.multiplayer.ClientLevel;
import org.joml.Matrix4f;
import org.joml.Vector3f;

// Porting Lib 也给维度特效添加了同签名的回调。用独立名称，避免主世界冲突和海纳尔光照重复计算。
public interface IForgeDimensionSpecialEffects {
    default boolean ec5$renderSky(ClientLevel level, int ticks, float partialTick, PoseStack poseStack, Camera camera,
                                  Matrix4f projectionMatrix, boolean foggy, Runnable setupFog) {
        return false;
    }

    default void ec5$adjustLightmapColors(ClientLevel level, float partialTick, float skyDarken, float flicker,
                                          float skyLight, int block, int sky, Vector3f colors) {
    }
}
