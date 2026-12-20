package com.flameforge.essentialcraft5.shim.client.extensions;

import net.minecraft.client.Camera;
import net.minecraft.client.multiplayer.ClientLevel;
import org.joml.Matrix4f;
import org.joml.Vector3f;

public interface IDimensionSpecialEffectsExtension {
    default boolean ec5$renderSky(ClientLevel level, int ticks, float partialTick, Matrix4f modelView, Camera camera,
                              Matrix4f projectionMatrix, boolean foggy, Runnable setupFog) {
        return false;
    }

    default void ec5$adjustLightmapColors(ClientLevel level, float partialTick, float skyDarken, float flicker,
                                      float skyLight, int block, int sky, Vector3f colors) {
    }
}
