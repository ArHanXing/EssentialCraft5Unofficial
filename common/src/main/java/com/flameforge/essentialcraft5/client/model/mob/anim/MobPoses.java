package com.flameforge.essentialcraft5.client.model.mob.anim;

import net.minecraft.client.animation.AnimationDefinition;
import net.minecraft.client.animation.KeyframeAnimations;
import net.minecraft.client.model.HierarchicalModel;
import net.minecraft.client.model.geom.ModelPart;
import net.minecraft.util.Mth;
import org.joml.Vector3f;

// 转角输入都是度，内部换成弧度
public final class MobPoses {

    private static final float DEG = Mth.DEG_TO_RAD;
    private static final Vector3f CACHE = new Vector3f();

    private MobPoses() {
    }

    public static void resetPose(ModelPart root) {
        root.getAllParts().forEach(ModelPart::resetPose);
    }

    public static void look(ModelPart head, float netHeadYaw, float headPitch, float maxYaw, float maxPitch) {
        head.yRot += Mth.clamp(netHeadYaw, -maxYaw, maxYaw) * DEG;
        head.xRot += Mth.clamp(headPitch, -maxPitch, maxPitch) * DEG;
    }

    public static void swingPair(ModelPart left, ModelPart right, float limbSwing, float limbSwingAmount, float speed, float amplitude) {
        float swing = Mth.cos(limbSwing * speed) * amplitude * DEG * limbSwingAmount;
        left.xRot += swing;
        right.xRot -= swing;
    }

    public static void hover(ModelPart part, float ageInTicks, float periodTicks, float amplitude) {
        part.y += Mth.sin(ageInTicks * Mth.TWO_PI / Math.max(1F, periodTicks)) * amplitude;
    }

    public static void spin(ModelPart part, float ageInTicks, float degreesPerTick) {
        part.yRot += Mth.wrapDegrees(ageInTicks * degreesPerTick) * DEG;
    }

    public static void breathe(ModelPart part, float ageInTicks, float periodTicks, float amount) {
        float s = 1F + Mth.sin(ageInTicks * Mth.TWO_PI / Math.max(1F, periodTicks)) * amount;
        part.yScale *= s;
    }

    // 先回到初始姿势再摆关键帧；要叠在程序姿势上的，先调这个再自己加
    public static void applyAt(HierarchicalModel<?> model, AnimationDefinition definition, float seconds) {
        resetPose(model.root());
        float clamped = Math.max(0F, Math.min(seconds, definition.lengthInSeconds()));
        KeyframeAnimations.animate(model, definition, (long) (clamped * 1000F), 1F, CACHE);
    }
}
