package com.flameforge.essentialcraft5.client.render;

import com.flameforge.essentialcraft5.EssentialCraft5;
import com.flameforge.essentialcraft5.blockentity.MithrilineCrystalPillarBlockEntity;
import com.flameforge.essentialcraft5.client.guide.StaticBlockPreview;
import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.VertexConsumer;
import com.mojang.math.Axis;
import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.LightTexture;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.RenderType;
import net.minecraft.client.renderer.block.model.BakedQuad;
import net.minecraft.client.renderer.blockentity.BlockEntityRenderer;
import net.minecraft.client.renderer.blockentity.BlockEntityRendererProvider;
import net.minecraft.client.renderer.texture.OverlayTexture;
import net.minecraft.client.resources.model.BakedModel;
import net.minecraft.client.resources.model.ModelResourceLocation;
import net.minecraft.core.Direction;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.util.RandomSource;
import net.minecraft.world.inventory.InventoryMenu;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.AABB;
import net.neoforged.neoforge.client.model.data.ModelData;
import org.jetbrains.annotations.Nullable;

// 模型的 MTL 用白色漫反射、贴图指向 block/model/mithrilinecrystal，原作是黑色漫反射和护板贴图（原作 TESR 自己绑贴图所以没受影响）；
// 重跑 import_assets.py 会把它改回去。
public class MithrilineCrystalPillarRenderer implements BlockEntityRenderer<MithrilineCrystalPillarBlockEntity>, StaticBlockPreview {

    // 浮起高度 0~30 对应底座上方 0~1 格
    private static final float PREVIEW_SPIN = 20F;
    private static final float PREVIEW_MOVEMENT = 15F;

    public static final ResourceLocation MODEL = EssentialCraft5.id("block/mithriline_crystal_pillar_floating");
    private static final float ALPHA = 0.9F;
    // 原作关了光照、按透明度混合；原版实体的 RenderType 都按法线分明暗面，信标光柱的不会，所以借它的。
    // 水晶是凸的，背面剔除后不写深度也不会有前后遮挡的问题。
    private static final RenderType RENDER_TYPE = RenderType.beaconBeam(InventoryMenu.BLOCK_ATLAS, true);

    private final RandomSource random = RandomSource.create();
    private final ModelResourceLocation model;

    public MithrilineCrystalPillarRenderer(BlockEntityRendererProvider.Context context) {
        this(context, MODEL);
    }

    // 模型要在模块自己的客户端类里用 ModelEvent.RegisterAdditional 登记
    public MithrilineCrystalPillarRenderer(BlockEntityRendererProvider.Context context, ResourceLocation model) {
        this.model = ModelResourceLocation.standalone(model);
    }

    @Override
    public void render(MithrilineCrystalPillarBlockEntity be, float partialTick, PoseStack pose, MultiBufferSource buffers,
                       int light, int overlay) {
        Level level = be.getLevel();
        if (level == null) {
            return;
        }
        // 先在 long 上取模再加 partialTick：游戏时间大了以后 float 装不下小数，动画会一顿一顿的
        long time = level.getGameTime();
        float spin = (time % 45 + partialTick) * 8F;
        float movement = time % 60 + partialTick;
        if (movement > 30F) {
            movement = 60F - movement;
        }
        drawCrystal(pose, buffers, spin, movement);
    }

    @Override
    public void renderPreview(BlockState state, PoseStack pose, MultiBufferSource buffers) {
        drawCrystal(pose, buffers, PREVIEW_SPIN, PREVIEW_MOVEMENT);
    }

    private void drawCrystal(PoseStack pose, MultiBufferSource buffers, float spin, float movement) {
        BakedModel model = Minecraft.getInstance().getModelManager().getModel(this.model);
        pose.pushPose();
        pose.translate(0.5F, movement / 30F, 0.5F);
        pose.mulPose(Axis.YP.rotationDegrees(spin));
        pose.scale(2F, 2F, 2F);
        VertexConsumer consumer = buffers.getBuffer(RENDER_TYPE);
        PoseStack.Pose last = pose.last();
        for (Direction side : Direction.values()) {
            draw(model, side, last, consumer);
        }
        draw(model, null, last, consumer);
        pose.popPose();
    }

    private void draw(BakedModel model, @Nullable Direction side, PoseStack.Pose pose, VertexConsumer consumer) {
        random.setSeed(42L);
        for (BakedQuad quad : model.getQuads(null, side, random, ModelData.EMPTY, null)) {
            // 不读模型自带的顶点色；光照、覆盖层这两项信标光柱的着色器不用，照常填
            consumer.putBulkData(pose, quad, 1F, 1F, 1F, ALPHA, LightTexture.FULL_BRIGHT, OverlayTexture.NO_OVERLAY, false);
        }
    }

    @Override
    public AABB getRenderBoundingBox(MithrilineCrystalPillarBlockEntity be) {
        return be.getRenderBoundingBox();
    }
}
