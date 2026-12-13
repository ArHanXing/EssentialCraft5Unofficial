package com.flameforge.essentialcraft5.shim.client.model.geometry;

import net.minecraft.client.renderer.block.model.BlockModel;
import net.minecraft.resources.ResourceLocation;

public record StandaloneGeometryBakingContext(ResourceLocation id, BlockModel model, boolean isGui3d,
                                              boolean useBlockLight) implements IGeometryBakingContext {
    public static Builder builder(IGeometryBakingContext source) {
        return new Builder(source);
    }

    public static final class Builder {
        private final BlockModel model;
        private boolean gui3d;
        private boolean blockLight;

        private Builder(IGeometryBakingContext source) {
            model = source.model();
            gui3d = source.isGui3d();
            blockLight = source.useBlockLight();
        }

        public Builder withGui3d(boolean value) {
            gui3d = value;
            return this;
        }

        public Builder withUseBlockLight(boolean value) {
            blockLight = value;
            return this;
        }

        public StandaloneGeometryBakingContext build(ResourceLocation id) {
            return new StandaloneGeometryBakingContext(id, model, gui3d, blockLight);
        }
    }
}
