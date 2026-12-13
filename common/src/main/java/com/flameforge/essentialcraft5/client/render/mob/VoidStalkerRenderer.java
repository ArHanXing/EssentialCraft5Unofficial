package com.flameforge.essentialcraft5.client.render.mob;

import com.flameforge.essentialcraft5.client.model.mob.VoidStalkerModel;
import com.flameforge.essentialcraft5.entity.mob.VoidStalkerEntity;
import net.minecraft.client.renderer.RenderType;
import net.minecraft.client.renderer.entity.EntityRendererProvider;
import org.jetbrains.annotations.Nullable;

// 模型不透明度不到 1 时身体换成半透明的 RenderType；发光层跟着变暗但留一点，相位时还看得见它在哪
public class VoidStalkerRenderer extends ECMobRenderer<VoidStalkerEntity, VoidStalkerModel> {

    static final float MIN_GLOW = 0.45F;

    public VoidStalkerRenderer(EntityRendererProvider.Context context) {
        super(context, new VoidStalkerModel(context.bakeLayer(VoidStalkerModel.LAYER)), 0.6F, "void_stalker");
        withGlow();
        withElite();
    }

    @Override
    protected @Nullable RenderType getRenderType(VoidStalkerEntity entity, boolean bodyVisible, boolean translucent, boolean glowing) {
        if (bodyVisible && !translucent && getModel().alpha() < 1F) {
            return RenderType.entityTranslucent(getTextureLocation(entity));
        }
        return super.getRenderType(entity, bodyVisible, translucent, glowing);
    }

    @Override
    public float glowAlpha(VoidStalkerEntity entity, float partialTick) {
        return Math.max(MIN_GLOW, entity.phaseAlpha(partialTick));
    }
}
