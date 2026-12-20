package com.flameforge.essentialcraft5.shim.client.event;

import com.flameforge.essentialcraft5.shim.client.extensions.IDimensionSpecialEffectsExtension;
import com.flameforge.essentialcraft5.shim.bus.api.Event;
import net.fabricmc.fabric.api.client.rendering.v1.DimensionRenderingRegistry;
import net.fabricmc.fabric.api.client.rendering.v1.WorldRenderContext;
import net.minecraft.client.Camera;
import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.DimensionSpecialEffects;
import net.minecraft.client.renderer.FogRenderer;
import net.minecraft.core.BlockPos;
import net.minecraft.core.registries.Registries;
import net.minecraft.resources.ResourceKey;
import net.minecraft.resources.ResourceLocation;

public final class RegisterDimensionSpecialEffectsEvent extends Event {
    public void register(ResourceLocation id, DimensionSpecialEffects effects) {
        DimensionRenderingRegistry.registerDimensionEffects(id, effects);
        // 海纳尔的维度和维度特效共用一个名字。
        DimensionRenderingRegistry.registerSkyRenderer(ResourceKey.create(Registries.DIMENSION, id),
                context -> renderSky(context, effects));
    }

    private static void renderSky(WorldRenderContext context, DimensionSpecialEffects effects) {
        Camera camera = context.camera();
        BlockPos pos = camera.getBlockPosition();
        // 1.21.1 的 LevelRenderer 传的是相机的 x 和 y。
        boolean foggy = effects.isFoggyAt(pos.getX(), pos.getY()) || Minecraft.getInstance().gui.getBossOverlay().shouldCreateWorldFog();
        float distance = context.gameRenderer().getRenderDistance();
        float tick = context.tickCounter().getGameTimeDeltaPartialTick(false);
        Runnable setupFog = () -> FogRenderer.setupFog(camera, FogRenderer.FogMode.FOG_SKY, distance, foggy, tick);
        ((IDimensionSpecialEffectsExtension) effects).ec5$renderSky(context.world(), (int) context.world().getGameTime(),
                tick, context.positionMatrix(), camera, context.projectionMatrix(), foggy, setupFog);
    }
}
