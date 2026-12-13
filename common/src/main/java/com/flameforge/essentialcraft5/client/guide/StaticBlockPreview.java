package com.flameforge.essentialcraft5.client.guide;

import com.mojang.blaze3d.vertex.PoseStack;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraftforge.api.distmarker.Dist;
import net.minecraftforge.api.distmarker.OnlyIn;

// 渲染器本身按世界时间转，直接拿来画就成了阅读栏里一直在动的东西，实现这个接口的在手册里画固定的一帧。
// 坐标系和方块实体渲染器一样，方块的西北下角为原点。
@OnlyIn(Dist.CLIENT)
public interface StaticBlockPreview {

    void renderPreview(BlockState state, PoseStack pose, MultiBufferSource buffers);
}
