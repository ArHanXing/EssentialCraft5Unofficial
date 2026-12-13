package com.flameforge.essentialcraft5.shim.client.extensions.common;

import net.fabricmc.fabric.api.client.render.fluid.v1.FluidRenderHandler;
import net.fabricmc.fabric.api.client.render.fluid.v1.FluidRenderHandlerRegistry;
import net.minecraft.client.renderer.texture.MissingTextureAtlasSprite;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.level.material.Fluid;
import net.minecraft.world.level.material.FluidState;

public record IClientFluidTypeExtensions(Fluid fluid, FluidRenderHandler renderer) {
    public static IClientFluidTypeExtensions of(FluidState state) {
        return of(state.getType());
    }

    public static IClientFluidTypeExtensions of(Fluid fluid) {
        return new IClientFluidTypeExtensions(fluid, FluidRenderHandlerRegistry.INSTANCE.get(fluid));
    }

    public int getTintColor() {
        return renderer == null ? -1 : renderer.getFluidColor(null, null, fluid.defaultFluidState()) | 0xff000000;
    }

    public ResourceLocation getStillTexture() {
        if (renderer == null) {
            return MissingTextureAtlasSprite.getLocation();
        }
        var sprites = renderer.getFluidSprites(null, null, fluid.defaultFluidState());
        return sprites.length == 0 || sprites[0] == null ? MissingTextureAtlasSprite.getLocation() : sprites[0].contents().name();
    }
}
