package com.flameforge.essentialcraft5.client.model.mob.anim;

import com.flameforge.essentialcraft5.entity.anim.MobAnimStates;
import net.minecraft.client.animation.AnimationDefinition;
import net.minecraft.client.model.HierarchicalModel;
import net.minecraft.client.model.geom.ModelPart;
import net.minecraft.client.renderer.RenderType;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.entity.Entity;
import org.jetbrains.annotations.Nullable;

import java.util.function.Function;

// 每帧先 resetPose 回到初始姿势：关键帧都是在初始姿势上叠加的；之后是程序姿势 pose，再播 MobAnimStates 里正在播的段。
// 没有动画的模型 animStates 返回 null；展示厅定格时 speed() 是 0，画面停住。
public abstract class ECAnimatedModel<T extends Entity> extends HierarchicalModel<T> {

    private final ModelPart root;

    protected ECAnimatedModel(ModelPart root) {
        this(root, RenderType::entityCutoutNoCull);
    }

    protected ECAnimatedModel(ModelPart root, Function<ResourceLocation, RenderType> renderType) {
        super(renderType);
        this.root = root;
    }

    @Override
    public ModelPart root() {
        return root;
    }

    @Override
    public void setupAnim(T entity, float limbSwing, float limbSwingAmount, float ageInTicks, float netHeadYaw, float headPitch) {
        MobPoses.resetPose(root);
        pose(entity, limbSwing, limbSwingAmount, ageInTicks, netHeadYaw, headPitch);
        MobAnimStates states = animStates(entity);
        if (states == null) {
            return;
        }
        float speed = states.speed();
        for (int slot = 0; slot < states.size(); slot++) {
            AnimationDefinition definition = animation(slot);
            if (definition != null) {
                animate(states.get(slot), definition, ageInTicks, speed);
            }
        }
    }

    protected void pose(T entity, float limbSwing, float limbSwingAmount, float ageInTicks, float netHeadYaw, float headPitch) {
    }

    protected abstract @Nullable MobAnimStates animStates(T entity);

    protected abstract @Nullable AnimationDefinition animation(int slot);
}
