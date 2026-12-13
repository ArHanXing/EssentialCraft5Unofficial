package com.flameforge.essentialcraft5.client.render;

import com.flameforge.essentialcraft5.EssentialCraft5;
import com.flameforge.essentialcraft5.blockentity.MagicalMirrorBlockEntity;
import com.flameforge.essentialcraft5.client.guide.StaticBlockPreview;
import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.VertexConsumer;
import com.mojang.math.Axis;
import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.LightTexture;
import net.minecraft.client.renderer.RenderType;
import net.minecraft.client.renderer.block.model.BakedQuad;
import net.minecraft.client.renderer.blockentity.BlockEntityRenderer;
import net.minecraft.client.renderer.blockentity.BlockEntityRendererProvider;
import net.minecraft.client.renderer.texture.OverlayTexture;
import net.minecraft.client.resources.model.BakedModel;
import net.minecraft.client.resources.model.ModelResourceLocation;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.util.Mth;
import net.minecraft.util.RandomSource;
import net.minecraft.world.inventory.InventoryMenu;
import net.minecraft.world.item.ItemDisplayContext;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.AABB;
import net.neoforged.neoforge.client.model.data.ModelData;
import org.jetbrains.annotations.Nullable;

// 变换照抄原作 RenderMagicalMirror；原作飞行起点 0.5 格、和上升终点 0.7 差 0.2 会跳一下，这里接上了。
// 模型逐面画、不读自带顶点色（原作 MTL 的漫反射是黑色）；渲染范围只包住镜子到目标，不像原作那样全局渲染。
public class MagicalMirrorRenderer implements BlockEntityRenderer<MagicalMirrorBlockEntity>, StaticBlockPreview {

    /** 额外模型：models/block/magical_mirror_frame.json（mirror.obj 只留 pCube2） */
    public static final ResourceLocation FRAME = EssentialCraft5.id("block/magical_mirror_frame");
    /** 额外模型：models/block/magical_mirror_glass.json（mirror.obj 只留 pPlane1） */
    public static final ResourceLocation GLASS = EssentialCraft5.id("block/magical_mirror_glass");

    private static final ModelResourceLocation FRAME_MODEL = ModelResourceLocation.standalone(FRAME);
    private static final ModelResourceLocation GLASS_MODEL = ModelResourceLocation.standalone(GLASS);

    private static final RenderType FRAME_TYPE = RenderType.entityCutout(InventoryMenu.BLOCK_ATLAS);
    private static final RenderType GLASS_TYPE = RenderType.entityCutoutNoCull(InventoryMenu.BLOCK_ATLAS);

    private final RandomSource random = RandomSource.create();

    public MagicalMirrorRenderer(BlockEntityRendererProvider.Context context) {
    }

    @Override
    public void render(MagicalMirrorBlockEntity mirror, float partialTick, PoseStack pose, MultiBufferSource buffers,
                       int light, int overlay) {
        Level level = mirror.getLevel();
        if (level == null) {
            return;
        }
        // 先在 long 上取模再加 partialTick：游戏时间大了以后 float 装不下小数，动画会一顿一顿的
        long time = level.getGameTime();
        float cycle = time % 120 + partialTick;
        float bob = cycle <= 60F ? cycle / 240F : 0.5F - cycle / 240F;
        BlockPos pos = mirror.getBlockPos();
        BlockPos target = mirror.getTarget();

        pose.pushPose();
        pose.translate(0.5F, -0.5F + bob, 0.5F);
        if (target != null) {
            double dx = target.getX() - pos.getX();
            double dy = target.getY() - pos.getY() - bob;
            double dz = target.getZ() - pos.getZ();
            float yaw = (float) (-Math.toDegrees(Math.atan2(dz, dx)) - 90D);
            float pitch = (float) Math.toDegrees(Math.atan2(dy, Math.sqrt(dx * dx + dz * dz)));
            pose.mulPose(Axis.YP.rotationDegrees(yaw));
            pose.mulPose(Axis.XP.rotationDegrees(pitch));
        }
        var models = Minecraft.getInstance().getModelManager();
        draw(models.getModel(FRAME_MODEL), pose.last(), buffers.getBuffer(FRAME_TYPE), 1F, light);
        float green = 1F;
        if (mirror.isTransferring()) {
            float pulse = time % 20 + partialTick;
            green = pulse <= 10F ? 1F - pulse / 10F : (pulse - 10F) / 10F;
        }
        draw(models.getModel(GLASS_MODEL), pose.last(), buffers.getBuffer(GLASS_TYPE), green, light);
        pose.popPose();

        ItemStack sample = mirror.getSample();
        if (mirror.isTransferring() && !sample.isEmpty() && target != null) {
            renderFlyingItem(mirror, sample, pos, target, time, partialTick, pose, buffers, light, level);
        }
    }

    private void renderFlyingItem(MagicalMirrorBlockEntity mirror, ItemStack sample, BlockPos pos, BlockPos target, long time,
                                  float partialTick, PoseStack pose, MultiBufferSource buffers, int light, Level level) {
        float duration = Math.max(3, mirror.getDuration());
        float elapsed = Mth.clamp((float) (time - mirror.getStartTick()) + partialTick, 0F, duration);
        float rise = duration / 3F;
        double x;
        double y;
        double z;
        if (elapsed < rise) {
            x = 0.5D;
            y = -0.3D + elapsed / rise;
            z = 0.5D;
        } else {
            double f = (elapsed - rise) / (duration - rise);
            x = 0.5D + (target.getX() - pos.getX()) * f;
            y = 0.7D + (target.getY() - pos.getY() + 0.5D - 0.7D) * f;
            z = 0.5D + (target.getZ() - pos.getZ()) * f;
        }
        pose.pushPose();
        pose.translate(x, y, z);
        pose.mulPose(Axis.YP.rotationDegrees(time % 360 + partialTick));
        Minecraft.getInstance().getItemRenderer().renderStatic(sample, ItemDisplayContext.GROUND, light, OverlayTexture.NO_OVERLAY,
                pose, buffers, level, (int) pos.asLong());
        pose.popPose();
    }

    private static final float PREVIEW_BOB = 0.125F;

    @Override
    public void renderPreview(BlockState state, PoseStack pose, MultiBufferSource buffers) {
        var models = Minecraft.getInstance().getModelManager();
        pose.pushPose();
        pose.translate(0.5F, -0.5F + PREVIEW_BOB, 0.5F);
        draw(models.getModel(FRAME_MODEL), pose.last(), buffers.getBuffer(FRAME_TYPE), 1F, LightTexture.FULL_BRIGHT);
        draw(models.getModel(GLASS_MODEL), pose.last(), buffers.getBuffer(GLASS_TYPE), 1F, LightTexture.FULL_BRIGHT);
        pose.popPose();
    }

    private void draw(BakedModel model, PoseStack.Pose pose, VertexConsumer consumer, float green, int light) {
        for (Direction side : Direction.values()) {
            drawQuads(model, side, pose, consumer, green, light);
        }
        drawQuads(model, null, pose, consumer, green, light);
    }

    private void drawQuads(BakedModel model, @Nullable Direction side, PoseStack.Pose pose, VertexConsumer consumer, float green, int light) {
        random.setSeed(42L);
        for (BakedQuad quad : model.getQuads(null, side, random, ModelData.EMPTY, null)) {
            consumer.putBulkData(pose, quad, 1F, green, 1F, 1F, light, OverlayTexture.NO_OVERLAY, false);
        }
    }

    @Override
    public boolean shouldRenderOffScreen(MagicalMirrorBlockEntity mirror) {
        return false;
    }

    @Override
    public AABB getRenderBoundingBox(MagicalMirrorBlockEntity be) {
        return be.getRenderBoundingBox();
    }
}
