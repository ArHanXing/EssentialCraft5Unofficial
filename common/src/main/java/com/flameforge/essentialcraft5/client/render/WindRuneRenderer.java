package com.flameforge.essentialcraft5.client.render;

import com.flameforge.essentialcraft5.EssentialCraft5;
import com.flameforge.essentialcraft5.blockentity.WindRuneBlockEntity;
import com.flameforge.essentialcraft5.client.vfx.machine.MachineVfx;
import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.VertexConsumer;
import net.minecraft.client.renderer.LightTexture;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.RenderType;
import net.minecraft.client.renderer.blockentity.BlockEntityRenderer;
import net.minecraft.client.renderer.blockentity.BlockEntityRendererProvider;
import net.minecraft.client.renderer.texture.OverlayTexture;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.level.Level;
import net.minecraft.world.phys.AABB;
import org.joml.Matrix4f;

// 原作用 rune.obj 里一个菱形面，转 45° 后是 3×3 的正方形，这里直接画这个四边形，v 照 DummyCore 翻成 1 − v。
// 原作沿用方块处的光照，这里用满亮度：本来就是发光的魔法图案，夜里也该看得见。
public class WindRuneRenderer implements BlockEntityRenderer<WindRuneBlockEntity> {

    public static final ResourceLocation TEXTURE = EssentialCraft5.id("textures/block/model/windrune.png");
    /** 原作 translate(y − 0.2) + 顶点 y 0.25 */
    private static final float HEIGHT = 0.05F;
    /** 原作 c 的下限 */
    private static final float MIN_BRIGHTNESS = 0.2F;

    public WindRuneRenderer(BlockEntityRendererProvider.Context context) {
    }

    @Override
    public void render(WindRuneBlockEntity be, float partialTick, PoseStack pose, MultiBufferSource buffers, int light, int overlay) {
        Level level = be.getLevel();
        if (level == null || !be.isFormed()) {
            return;
        }
        float movement = (level.getGameTime() % 60L) + partialTick;
        if (movement > 30F) {
            movement = 60F - movement;
        }
        float c = Math.max(MIN_BRIGHTNESS, movement / 30F);
        VertexConsumer consumer = buffers.getBuffer(RenderType.entityTranslucent(TEXTURE));
        Matrix4f matrix = pose.last().pose();
        PoseStack.Pose normal = pose.last();
        // 方块坐标系里中心 (0.5, 0.5)，四角 −1 ~ 2；贴图坐标照原作 OBJ 转 45° 以后的对应关系
        vertex(consumer, matrix, normal, 2F, 2F, 0F, 1F, c);
        vertex(consumer, matrix, normal, 2F, -1F, 1F, 1F, c);
        vertex(consumer, matrix, normal, -1F, -1F, 1F, 0F, c);
        vertex(consumer, matrix, normal, -1F, 2F, 0F, 0F, c);
        MachineVfx.submit(MachineVfx.WIND, be, be.getBlockPos().getX() + 0.5D, be.getBlockPos().getY(), be.getBlockPos().getZ() + 0.5D);
    }

    private static void vertex(VertexConsumer consumer, Matrix4f matrix, PoseStack.Pose normal, float x, float z, float u, float v, float c) {
        consumer.addVertex(matrix, x, HEIGHT, z).setColor(c, c, c, 1F).setUv(u, v).setOverlay(OverlayTexture.NO_OVERLAY)
                .setLight(LightTexture.FULL_BRIGHT).setNormal(normal, 0F, 1F, 0F);
    }

    /** 图案伸出本格一圈，按 getRenderBoundingBox（3×3）剔除 */
    @Override
    public boolean shouldRenderOffScreen(WindRuneBlockEntity be) {
        return true;
    }

    @Override
    public AABB getRenderBoundingBox(WindRuneBlockEntity be) {
        return be.getRenderBoundingBox();
    }
}
