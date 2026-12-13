package com.flameforge.essentialcraft5.shim.core.model;

import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.VertexConsumer;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.RenderType;
import net.minecraft.client.renderer.block.BlockRenderDispatcher;
import net.minecraft.client.renderer.block.model.BakedQuad;
import net.minecraft.client.renderer.block.model.FaceBakery;
import net.minecraft.core.Direction;
import net.minecraft.world.level.block.RenderShape;
import net.minecraft.world.level.block.state.BlockState;
import org.joml.Vector3f;

public final class ModelDraw {
    private ModelDraw() {}

    public static void movingBlock(BlockRenderDispatcher dispatcher, BlockState state, PoseStack pose,
                                   MultiBufferSource buffers, int light, int overlay, RenderType layer) {
        MultiBufferSource selected = state.getRenderShape() == RenderShape.MODEL ? ignored -> buffers.getBuffer(layer) : buffers;
        dispatcher.renderSingleBlock(state, pose, selected, light, overlay);
    }

    // 这个版本的 putBulkData 固定输出不透明顶点，悬浮水晶需要保留传入的透明度。
    public static void crystal(VertexConsumer consumer, PoseStack.Pose pose, BakedQuad quad, float alpha, int light, int overlay) {
        Direction side = quad.getDirection();
        Vector3f normal = new Vector3f(side.getStepX(), side.getStepY(), side.getStepZ()).mul(pose.normal());
        Vector3f point = new Vector3f();
        int[] data = quad.getVertices();
        for (int i = 0; i < data.length; i += FaceBakery.VERTEX_INT_SIZE) {
            point.set(Float.intBitsToFloat(data[i]), Float.intBitsToFloat(data[i + 1]), Float.intBitsToFloat(data[i + 2]));
            pose.pose().transformPosition(point);
            consumer.vertex(point.x, point.y, point.z, 1F, 1F, 1F, alpha,
                    Float.intBitsToFloat(data[i + 4]), Float.intBitsToFloat(data[i + 5]),
                    overlay, light, normal.x, normal.y, normal.z);
        }
    }
}
