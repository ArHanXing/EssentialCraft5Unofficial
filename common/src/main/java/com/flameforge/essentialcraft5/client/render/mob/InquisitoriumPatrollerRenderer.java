package com.flameforge.essentialcraft5.client.render.mob;

import com.flameforge.essentialcraft5.client.HologramClient;
import com.flameforge.essentialcraft5.client.render.HologramRenderer;
import com.flameforge.essentialcraft5.entity.mob.hoanna.InquisitoriumPatrollerEntity;
import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.VertexConsumer;
import net.minecraft.client.model.HumanoidModel;
import net.minecraft.client.model.geom.ModelPart;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.RenderType;
import net.minecraft.client.renderer.entity.EntityRendererProvider;
import net.minecraft.client.renderer.entity.MobRenderer;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.util.FastColor;
import org.jetbrains.annotations.Nullable;

// 不画新贴图，借全息投影的人形模型层和贴图、同一种发光影子的混合；全息投影自己的渲染器和模型不动。
// 精英染成金色，和普通的青色一眼分开。
public class InquisitoriumPatrollerRenderer extends MobRenderer<InquisitoriumPatrollerEntity, InquisitoriumPatrollerRenderer.PatrollerModel> {

    public static final float SCALE = 0.6F;
    // 全息投影是 0.2，缩小以后太淡，加一点
    public static final float ALPHA = 0.32F;
    public static final float LEG_FADE = 0.4F;
    public static final float[] CYAN = {0.55F, 1F, 1F};
    public static final float[] GOLD = {1F, 0.82F, 0.4F};

    public InquisitoriumPatrollerRenderer(EntityRendererProvider.Context context) {
        super(context, new PatrollerModel(context.bakeLayer(HologramClient.HOLOGRAM_LAYER)), 0.3F);
    }

    @Override
    public ResourceLocation getTextureLocation(InquisitoriumPatrollerEntity entity) {
        return HologramRenderer.TEXTURE;
    }

    @Override
    protected @Nullable RenderType getRenderType(InquisitoriumPatrollerEntity entity, boolean bodyVisible, boolean translucent, boolean glowing) {
        return bodyVisible || translucent ? HologramRenderer.ghost(HologramRenderer.TEXTURE) : super.getRenderType(entity, bodyVisible, translucent, glowing);
    }

    @Override
    protected void scale(InquisitoriumPatrollerEntity entity, PoseStack pose, float partialTick) {
        float scale = SCALE * entity.getScale();
        pose.scale(scale, scale, scale);
    }

    @Override
    public void render(InquisitoriumPatrollerEntity entity, float yaw, float partialTick, PoseStack pose, MultiBufferSource buffers, int light) {
        model.tint = entity.isElite() ? GOLD : CYAN;
        shadowRadius = 0.3F * entity.getScale();
        super.render(entity, yaw, partialTick, pose, buffers, light);
    }

    public static final class PatrollerModel extends HumanoidModel<InquisitoriumPatrollerEntity> {

        float[] tint = CYAN;

        PatrollerModel(ModelPart root) {
            super(root);
        }

        @Override
        public void setupAnim(InquisitoriumPatrollerEntity entity, float limbSwing, float limbSwingAmount, float ageInTicks, float netHeadYaw,
                              float headPitch) {
            // 悬停的影子不迈步：腿只跟着慢慢飘
            super.setupAnim(entity, 0F, 0F, ageInTicks, netHeadYaw, headPitch);
            rightLeg.xRot = 0.15F + (float) Math.sin(ageInTicks * 0.08F) * 0.08F;
            leftLeg.xRot = 0.15F - (float) Math.sin(ageInTicks * 0.08F) * 0.08F;
            if (entity.isCasting()) {
                rightArm.xRot = -2.6F;
                leftArm.xRot = -2.6F;
                rightArm.zRot = 0.25F;
                leftArm.zRot = -0.25F;
            }
        }

        @Override
        public void renderToBuffer(PoseStack pose, VertexConsumer consumer, int light, int overlay, int color) {
            float r = FastColor.ARGB32.red(color) / 255F * tint[0];
            float g = FastColor.ARGB32.green(color) / 255F * tint[1];
            float b = FastColor.ARGB32.blue(color) / 255F * tint[2];
            float body = FastColor.ARGB32.alpha(color) / 255F * ALPHA;
            int bodyColor = FastColor.ARGB32.colorFromFloat(body, r, g, b);
            int legColor = FastColor.ARGB32.colorFromFloat(body * LEG_FADE, r, g, b);
            head.render(pose, consumer, light, overlay, bodyColor);
            hat.render(pose, consumer, light, overlay, bodyColor);
            this.body.render(pose, consumer, light, overlay, bodyColor);
            rightArm.render(pose, consumer, light, overlay, bodyColor);
            leftArm.render(pose, consumer, light, overlay, bodyColor);
            rightLeg.render(pose, consumer, light, overlay, legColor);
            leftLeg.render(pose, consumer, light, overlay, legColor);
        }
    }
}
