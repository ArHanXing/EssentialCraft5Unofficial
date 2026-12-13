package com.flameforge.essentialcraft5.shim.client.extensions;

import com.mojang.blaze3d.vertex.PoseStack;
import net.minecraft.client.Camera;
import net.minecraft.client.multiplayer.ClientLevel;
import org.joml.Matrix4f;
import org.joml.Vector3f;

public interface IForgeDimensionSpecialEffects {
    default boolean renderSky(ClientLevel level, int ticks, float partialTick, PoseStack poseStack, Camera camera,
                              Matrix4f projectionMatrix, boolean foggy, Runnable setupFog) {
        return false;
    }

    default void adjustLightmapColors(ClientLevel level, float partialTick, float skyDarken, float flicker,
                                      float skyLight, int block, int sky, Vector3f colors) {
    }
}
