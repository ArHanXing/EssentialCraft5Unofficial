package com.flameforge.essentialcraft5.shim.client.model;

import java.util.ArrayList;
import java.util.List;
import java.util.Map;

import com.flameforge.essentialcraft5.shim.client.RenderTypeGroup;
import com.flameforge.essentialcraft5.shim.client.model.geometry.IGeometryBakingContext;
import net.minecraft.client.renderer.RenderType;
import net.minecraft.client.renderer.block.model.BakedQuad;
import net.minecraft.client.renderer.block.model.ItemOverrides;
import net.minecraft.client.renderer.block.model.ItemTransforms;
import net.minecraft.client.renderer.texture.TextureAtlasSprite;
import net.minecraft.client.resources.model.SimpleBakedModel;
import net.minecraft.core.Direction;

public final class CompositeModel {
    private CompositeModel() {}

    public static final class Baked extends SimpleBakedModel {
        private static final Map<Direction, List<BakedQuad>> NO_SIDES = Map.of(
                Direction.WEST, List.of(), Direction.EAST, List.of(), Direction.UP, List.of(),
                Direction.DOWN, List.of(), Direction.NORTH, List.of(), Direction.SOUTH, List.of());

        private final RenderType itemRenderType;

        private Baked(Builder builder) {
            super(List.copyOf(builder.quads), NO_SIDES, false, builder.gui3d, builder.blockLight,
                    builder.particle, builder.transforms, builder.overrides);
            itemRenderType = builder.renderType;
        }

        public RenderType itemRenderType() {
            return itemRenderType;
        }

        public static Builder builder(IGeometryBakingContext context, TextureAtlasSprite particle,
                                      ItemOverrides overrides, ItemTransforms transforms) {
            return new Builder(context, particle, overrides, transforms);
        }

        public static final class Builder {
            private final List<BakedQuad> quads = new ArrayList<>();
            private final boolean gui3d;
            private final boolean blockLight;
            private final ItemTransforms transforms;
            private final ItemOverrides overrides;
            private TextureAtlasSprite particle;
            private RenderType renderType;

            private Builder(IGeometryBakingContext context, TextureAtlasSprite particle,
                            ItemOverrides overrides, ItemTransforms transforms) {
                this.gui3d = context.isGui3d();
                this.blockLight = context.useBlockLight();
                this.particle = particle;
                this.overrides = overrides;
                this.transforms = transforms;
            }

            public void addQuads(RenderTypeGroup types, List<BakedQuad> layer) {
                if (renderType != null && renderType != types.entity()) {
                    throw new IllegalArgumentException("同一物品的各层需要共用渲染类型");
                }
                renderType = types.entity();
                quads.addAll(layer);
            }

            public void setParticle(TextureAtlasSprite sprite) {
                particle = sprite;
            }

            public Baked build() {
                return new Baked(this);
            }
        }
    }
}
