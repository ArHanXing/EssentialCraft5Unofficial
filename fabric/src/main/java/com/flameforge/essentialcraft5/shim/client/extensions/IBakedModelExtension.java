package com.flameforge.essentialcraft5.shim.client.extensions;

import java.util.List;

import com.flameforge.essentialcraft5.shim.client.ChunkRenderTypeSet;
import com.flameforge.essentialcraft5.shim.client.model.data.ModelData;
import com.mojang.blaze3d.vertex.PoseStack;
import net.minecraft.client.renderer.ItemBlockRenderTypes;
import net.minecraft.client.renderer.RenderType;
import net.minecraft.client.renderer.block.model.BakedQuad;
import net.minecraft.client.renderer.texture.TextureAtlasSprite;
import net.minecraft.client.resources.model.BakedModel;
import net.minecraft.core.Direction;
import net.minecraft.util.RandomSource;
import net.minecraft.world.item.ItemDisplayContext;
import net.minecraft.world.level.block.state.BlockState;

public interface IBakedModelExtension {
    default List<BakedQuad> getQuads(BlockState state, Direction side, RandomSource random, ModelData data, RenderType layer) {
        return ((BakedModel) this).getQuads(state, side, random);
    }

    default ChunkRenderTypeSet getRenderTypes(BlockState state, RandomSource random, ModelData data) {
        return ChunkRenderTypeSet.of(ItemBlockRenderTypes.getChunkRenderType(state));
    }

    default TextureAtlasSprite getParticleIcon(ModelData data) {
        return ((BakedModel) this).getParticleIcon();
    }

    default BakedModel applyTransform(ItemDisplayContext display, PoseStack pose, boolean leftHand) {
        BakedModel model = (BakedModel) this;
        model.getTransforms().getTransform(display).apply(leftHand, pose);
        return model;
    }
}
