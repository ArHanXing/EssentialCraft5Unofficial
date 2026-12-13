package com.flameforge.essentialcraft5.client.model.mob.anim;

import com.flameforge.essentialcraft5.client.model.mob.MatrixWraithModel;
import net.minecraft.client.animation.AnimationDefinition;

import static com.flameforge.essentialcraft5.client.model.mob.anim.MobKeyframes.*;

// BLINK_OUT 0.5 秒对上 BLINK_WINDUP = 10 刻，给人反应的时间
public final class MatrixWraithAnimations {

    public static final AnimationDefinition ATTACK = clip(0.5F)
            .addAnimation(MatrixWraithModel.RIGHT_ARM, rotation(
                    rot(0F, 0F, 0F, 0F), rot(0.15F, -85F, 0F, -10F), rot(0.3F, 35F, 0F, 0F, true), rot(0.5F, 0F, 0F, 0F)))
            .addAnimation(MatrixWraithModel.LEFT_ARM, rotation(
                    rot(0F, 0F, 0F, 0F), rot(0.15F, -85F, 0F, 10F), rot(0.3F, 35F, 0F, 0F, true), rot(0.5F, 0F, 0F, 0F)))
            .addAnimation(MatrixWraithModel.BODY, rotation(
                    rot(0F, 0F, 0F, 0F), rot(0.3F, 15F, 0F, 0F), rot(0.5F, 0F, 0F, 0F)))
            .addAnimation(MatrixWraithModel.HEAD, position(
                    pos(0F, 0F, 0F, 0F), pos(0.3F, 0F, -1F, -1.5F), pos(0.5F, 0F, 0F, 0F)))
            .build();

    public static final AnimationDefinition BLINK_OUT = clip(0.5F)
            .addAnimation(MatrixWraithModel.WRAITH, scaling(
                    scale(0F, 1F, 1F, 1F), scale(0.4F, 0.75F, 0.85F, 0.75F), scale(0.5F, 0.4F, 0.4F, 0.4F, true)))
            .addAnimation(MatrixWraithModel.RIGHT_ARM, rotation(
                    rot(0F, 0F, 0F, 0F), rot(0.3F, -60F, 0F, 45F), rot(0.5F, -60F, 0F, 45F)))
            .addAnimation(MatrixWraithModel.LEFT_ARM, rotation(
                    rot(0F, 0F, 0F, 0F), rot(0.3F, -60F, 0F, -45F), rot(0.5F, -60F, 0F, -45F)))
            .build();

    public static final AnimationDefinition BLINK_IN = clip(0.4F)
            .addAnimation(MatrixWraithModel.WRAITH, scaling(
                    scale(0F, 0.4F, 0.4F, 0.4F), scale(0.2F, 1.12F, 1.08F, 1.12F), scale(0.4F, 1F, 1F, 1F)))
            .addAnimation(MatrixWraithModel.RIGHT_ARM, rotation(
                    rot(0F, -40F, 0F, 30F), rot(0.4F, 0F, 0F, 0F)))
            .addAnimation(MatrixWraithModel.LEFT_ARM, rotation(
                    rot(0F, -40F, 0F, -30F), rot(0.4F, 0F, 0F, 0F)))
            .build();

    private MatrixWraithAnimations() {
    }
}
