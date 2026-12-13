package com.flameforge.essentialcraft5.client.render;

import com.flameforge.essentialcraft5.blockentity.MatrixAbsorberBlockEntity;
import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.math.Axis;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.blockentity.BlockEntityRenderer;
import net.minecraft.client.renderer.blockentity.BlockEntityRendererProvider;
import net.minecraft.client.renderer.entity.ItemRenderer;
import net.minecraft.world.item.ItemDisplayContext;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.Level;

// 原作按 dayTime 转，关了昼夜循环就停；这里按 gameTime，一直转
public class MatrixAbsorberRenderer implements BlockEntityRenderer<MatrixAbsorberBlockEntity> {

    private final ItemRenderer itemRenderer;

    public MatrixAbsorberRenderer(BlockEntityRendererProvider.Context context) {
        this.itemRenderer = context.getItemRenderer();
    }

    @Override
    public void render(MatrixAbsorberBlockEntity be, float partialTick, PoseStack pose, MultiBufferSource buffers,
                       int light, int overlay) {
        Level level = be.getLevel();
        ItemStack stack = be.getInventory().getStackInSlot(MatrixAbsorberBlockEntity.SLOT_SOUL_STONE);
        if (level == null || stack.isEmpty()) {
            return;
        }
        float time = (float) (level.getGameTime() % 360L) + partialTick;
        // 原作 upperIndex：0 → 180 → 0 的三角波
        float bob = time < 180F ? 180F - time : time - 180F;
        pose.pushPose();
        pose.translate(0.5D, 0.35D + bob / 500D, 0.5D);
        pose.mulPose(Axis.YP.rotationDegrees(time));
        pose.scale(0.5F, 0.5F, 0.5F);
        itemRenderer.renderStatic(stack, ItemDisplayContext.FIXED, light, overlay, pose, buffers, level,
                (int) be.getBlockPos().asLong());
        pose.popPose();
    }
}
