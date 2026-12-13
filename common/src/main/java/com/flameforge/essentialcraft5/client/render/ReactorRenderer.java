package com.flameforge.essentialcraft5.client.render;

import com.flameforge.essentialcraft5.EssentialCraft5;
import com.flameforge.essentialcraft5.block.ReactorBlock;
import com.flameforge.essentialcraft5.blockentity.ReactorBlockEntity;
import com.flameforge.essentialcraft5.client.vfx.machine.MachineVfx;
import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.VertexConsumer;
import net.minecraft.client.Minecraft;
import net.minecraft.client.resources.model.ModelResourceLocation;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.RenderType;
import net.minecraft.client.renderer.block.model.BakedQuad;
import net.minecraft.client.renderer.blockentity.BlockEntityRenderer;
import net.minecraft.client.renderer.blockentity.BlockEntityRendererProvider;
import net.minecraft.client.resources.model.BakedModel;
import net.minecraft.core.Direction;
import net.minecraft.util.RandomSource;
import net.minecraft.world.phys.AABB;
import net.neoforged.neoforge.client.model.data.ModelData;
import org.jetbrains.annotations.Nullable;

// 原作关了光照但照样吃所在位置的亮度，所以浮球用方块的实心渲染类型画：方块着色器不按法线算明暗，亮度按传进来的 light。
// 原作还载入了底座 OBJ mrureactor_btm，但从没画过，底座是方块模型。
public class ReactorRenderer implements BlockEntityRenderer<ReactorBlockEntity> {

    public static final ModelResourceLocation SPHERE = ModelResourceLocation.standalone(EssentialCraft5.id("block/reactor_sphere"));
    private static final float SCALE = 0.55F;
    /** 没成形时的颜色倍数（原作 GlStateManager.color(0.4, 0.4, 0.4)） */
    private static final float IDLE_SHADE = 0.4F;

    private final RandomSource random = RandomSource.create();

    public ReactorRenderer(BlockEntityRendererProvider.Context context) {
    }

    @Override
    public void render(ReactorBlockEntity be, float partialTick, PoseStack pose, MultiBufferSource buffers, int light, int overlay) {
        boolean formed = ReactorBlock.isFormed(be.getBlockState());
        BakedModel model = Minecraft.getInstance().getModelManager().getModel(SPHERE);
        float shade = formed ? 1F : IDLE_SHADE;
        pose.pushPose();
        pose.translate(0.5F, formed ? 0.5F : 0F, 0.5F);
        pose.scale(SCALE, SCALE, SCALE);
        VertexConsumer consumer = buffers.getBuffer(RenderType.solid());
        PoseStack.Pose last = pose.last();
        for (Direction side : Direction.values()) {
            draw(model, side, last, consumer, shade, light, overlay);
        }
        draw(model, null, last, consumer, shade, light, overlay);
        pose.popPose();

        if (formed && !be.arcs().isEmpty()) {
            MachineVfx.submit(MachineVfx.REACTOR, be, be.getBlockPos().getX() + 0.5D, be.getBlockPos().getY() + 1D, be.getBlockPos().getZ() + 0.5D);
        }
    }

    private void draw(BakedModel model, @Nullable Direction side, PoseStack.Pose pose, VertexConsumer consumer, float shade,
                      int light, int overlay) {
        random.setSeed(42L);
        for (BakedQuad quad : model.getQuads(null, side, random, ModelData.EMPTY, null)) {
            // 不读模型自带的顶点色（OBJ 的 Kd），颜色只由 shade 决定
            consumer.putBulkData(pose, quad, shade, shade, shade, 1F, light, overlay);
        }
    }

    @Override
    public AABB getRenderBoundingBox(ReactorBlockEntity be) {
        return be.getRenderBoundingBox();
    }
}
