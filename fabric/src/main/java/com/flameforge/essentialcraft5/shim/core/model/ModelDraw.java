package com.flameforge.essentialcraft5.shim.core.model;

import com.mojang.blaze3d.vertex.PoseStack;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.RenderType;
import net.minecraft.client.renderer.block.BlockRenderDispatcher;
import net.minecraft.world.level.block.RenderShape;
import net.minecraft.world.level.block.state.BlockState;

public final class ModelDraw {
    private ModelDraw() {}

    public static void movingBlock(BlockRenderDispatcher dispatcher, BlockState state, PoseStack pose,
                                   MultiBufferSource buffers, int light, int overlay, RenderType layer) {
        MultiBufferSource selected = state.getRenderShape() == RenderShape.MODEL ? ignored -> buffers.getBuffer(layer) : buffers;
        dispatcher.renderSingleBlock(state, pose, selected, light, overlay);
    }
}
