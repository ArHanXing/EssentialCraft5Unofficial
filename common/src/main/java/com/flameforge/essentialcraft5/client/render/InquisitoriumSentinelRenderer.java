package com.flameforge.essentialcraft5.client.render;

import com.flameforge.essentialcraft5.client.HologramClient;
import com.flameforge.essentialcraft5.entity.HologramEntity;
import com.flameforge.essentialcraft5.entity.InquisitoriumSentinelEntity;
import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.VertexConsumer;
import com.mojang.math.Axis;
import net.minecraft.client.model.HumanoidModel;
import net.minecraft.client.model.geom.ModelPart;
import net.minecraft.client.renderer.LightTexture;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.RenderType;
import net.minecraft.client.renderer.entity.EntityRendererProvider;
import net.minecraft.client.renderer.entity.ItemRenderer;
import net.minecraft.client.renderer.entity.MobRenderer;
import net.minecraft.client.renderer.entity.RenderLayerParent;
import net.minecraft.client.renderer.entity.layers.RenderLayer;
import net.minecraft.client.renderer.texture.OverlayTexture;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.util.FastColor;
import net.minecraft.world.item.ItemDisplayContext;
import net.minecraft.world.item.ItemStack;
import org.jetbrains.annotations.Nullable;

// 不另画贴图，借全息投影的模型和贴图换色，外面再画一层放大的品红影子当描边。
// 血条的紫色在服务端设（InquisitoriumSentinelEntity 构造器）。
public class InquisitoriumSentinelRenderer extends MobRenderer<InquisitoriumSentinelEntity, HumanoidModel<InquisitoriumSentinelEntity>> {

    public static final float[] TINT = {0.55F, 0.22F, 0.85F};
    public static final float[] OUTLINE = {1F, 0.15F, 1F};
    public static final float OUTLINE_SCALE = 1.08F;
    public static final float ECHO_ORBIT = 0.55F;
    public static final float ECHO_SCALE = 0.6F;

    private final ItemRenderer itemRenderer;

    public InquisitoriumSentinelRenderer(EntityRendererProvider.Context context) {
        super(context, new SentinelModel(context.bakeLayer(HologramClient.HOLOGRAM_LAYER)), 0.5F);
        this.itemRenderer = context.getItemRenderer();
        addLayer(new OutlineLayer(this));
    }

    @Override
    public ResourceLocation getTextureLocation(InquisitoriumSentinelEntity entity) {
        return HologramRenderer.TEXTURE;
    }

    @Override
    protected @Nullable RenderType getRenderType(InquisitoriumSentinelEntity entity, boolean bodyVisible, boolean translucent, boolean glowing) {
        return bodyVisible || translucent ? HologramRenderer.ghost(HologramRenderer.TEXTURE) : super.getRenderType(entity, bodyVisible, translucent, glowing);
    }

    @Override
    public void render(InquisitoriumSentinelEntity entity, float yaw, float partialTick, PoseStack pose, MultiBufferSource buffers, int light) {
        super.render(entity, yaw, partialTick, pose, buffers, light);
        float spin = (entity.tickCount + partialTick) % 360F;
        ItemStack core = HologramRenderer.coreFor(entity.attackId());
        pose.pushPose();
        pose.translate(0F, HologramRenderer.CORE_HEIGHT, 0F);
        pose.mulPose(Axis.YP.rotationDegrees(spin));
        itemRenderer.renderStatic(core, ItemDisplayContext.GROUND, LightTexture.FULL_BRIGHT, OverlayTexture.NO_OVERLAY, pose, buffers,
                entity.level(), entity.getId());
        int echo = entity.echoAttack();
        if (echo != HologramEntity.REST) {
            pose.mulPose(Axis.YP.rotationDegrees(-spin * 4F));
            pose.translate(ECHO_ORBIT, 0F, 0F);
            pose.scale(ECHO_SCALE, ECHO_SCALE, ECHO_SCALE);
            itemRenderer.renderStatic(HologramRenderer.coreFor(echo), ItemDisplayContext.GROUND, LightTexture.FULL_BRIGHT, OverlayTexture.NO_OVERLAY,
                    pose, buffers, entity.level(), entity.getId() + 1);
        }
        pose.popPose();
    }

    static final class SentinelModel extends HumanoidModel<InquisitoriumSentinelEntity> {

        SentinelModel(ModelPart root) {
            super(root);
        }

        @Override
        public void renderToBuffer(PoseStack pose, VertexConsumer consumer, int light, int overlay, int color) {
            renderTinted(pose, consumer, light, overlay, TINT, FastColor.ARGB32.alpha(color) / 255F);
        }

        void renderTinted(PoseStack pose, VertexConsumer consumer, int light, int overlay, float[] tint, float alpha) {
            super.renderToBuffer(pose, consumer, light, overlay, FastColor.ARGB32.colorFromFloat(alpha * HologramRenderer.ALPHA, tint[0], tint[1], tint[2]));
        }
    }

    static final class OutlineLayer extends RenderLayer<InquisitoriumSentinelEntity, HumanoidModel<InquisitoriumSentinelEntity>> {

        OutlineLayer(RenderLayerParent<InquisitoriumSentinelEntity, HumanoidModel<InquisitoriumSentinelEntity>> parent) {
            super(parent);
        }

        @Override
        public void render(PoseStack pose, MultiBufferSource buffers, int light, InquisitoriumSentinelEntity entity, float limbSwing,
                           float limbSwingAmount, float partialTick, float ageInTicks, float netHeadYaw, float headPitch) {
            if (entity.isInvisible() || !(getParentModel() instanceof SentinelModel model)) {
                return;
            }
            pose.pushPose();
            // 模型空间里 y 向下、身高 1.5 格，绕身体中间放大
            pose.translate(0F, 0.75F, 0F);
            pose.scale(OUTLINE_SCALE, OUTLINE_SCALE, OUTLINE_SCALE);
            pose.translate(0F, -0.75F, 0F);
            model.renderTinted(pose, buffers.getBuffer(HologramRenderer.ghost(HologramRenderer.TEXTURE)), light, OverlayTexture.NO_OVERLAY, OUTLINE, 0.6F);
            pose.popPose();
        }
    }
}
