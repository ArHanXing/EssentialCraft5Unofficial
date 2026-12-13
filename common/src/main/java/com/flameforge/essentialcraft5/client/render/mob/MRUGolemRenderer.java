package com.flameforge.essentialcraft5.client.render.mob;

import com.flameforge.essentialcraft5.client.model.mob.MRUGolemModel;
import com.flameforge.essentialcraft5.entity.mob.MRUGolemEntity;
import net.minecraft.client.renderer.entity.EntityRendererProvider;
import net.minecraft.util.Mth;

// 发光层的亮度表示护盾：供能时亮、蓄力冲击时最亮，聚集体挪远或抽干后暗下去，打的人一眼能看出护盾还在不在
public class MRUGolemRenderer extends ECMobRenderer<MRUGolemEntity, MRUGolemModel> {

    public MRUGolemRenderer(EntityRendererProvider.Context context) {
        super(context, new MRUGolemModel(context.bakeLayer(MRUGolemModel.LAYER)), 0.9F, "mru_golem");
        withGlow();
    }

    @Override
    public float glowAlpha(MRUGolemEntity entity, float partialTick) {
        if (entity.isCharging()) {
            return 1F;
        }
        if (entity.isShielded()) {
            return 0.8F + 0.2F * Mth.sin((entity.tickCount + partialTick) * 0.12F);
        }
        return 0.35F;
    }
}
