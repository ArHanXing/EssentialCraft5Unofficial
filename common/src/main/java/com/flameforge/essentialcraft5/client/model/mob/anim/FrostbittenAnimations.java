package com.flameforge.essentialcraft5.client.model.mob.anim;

import com.flameforge.essentialcraft5.client.model.mob.FrostbittenModel;
import net.minecraft.client.animation.AnimationDefinition;

import static com.flameforge.essentialcraft5.client.model.mob.anim.MobKeyframes.*;

// BREATH 前 1 秒对上 breath_charge = 20 刻，是给人闪开的预警；SEAL 举臂对上 elite_seal_warning = 20 刻，1.0 秒处往下砸
public final class FrostbittenAnimations {

    public static final AnimationDefinition ATTACK = clip(0.4F)
            .addAnimation(FrostbittenModel.RIGHT_ARM, rotation(
                    rot(0F, 0F, 0F, 0F), rot(0.12F, -110F, 0F, 10F), rot(0.25F, 20F, 0F, 0F, true), rot(0.4F, 0F, 0F, 0F)))
            .addAnimation(FrostbittenModel.BODY, rotation(
                    rot(0F, 0F, 0F, 0F), rot(0.25F, 8F, -10F, 0F), rot(0.4F, 0F, 0F, 0F)))
            .build();

    public static final AnimationDefinition BREATH = clip(1.4F)
            .addAnimation(FrostbittenModel.HEAD, rotation(
                    rot(0F, 0F, 0F, 0F), rot(0.8F, -30F, 0F, 0F), rot(1.0F, -32F, 0F, 0F), rot(1.1F, 20F, 0F, 0F, true), rot(1.4F, 0F, 0F, 0F)))
            .addAnimation(FrostbittenModel.HEAD, position(
                    pos(0F, 0F, 0F, 0F), pos(1.0F, 0F, 0F, 1F), pos(1.1F, 0F, 0F, -2F, true), pos(1.4F, 0F, 0F, 0F)))
            .addAnimation(FrostbittenModel.RIGHT_ARM, rotation(
                    rot(0F, 0F, 0F, 0F), rot(0.8F, 30F, 0F, 20F), rot(1.0F, 30F, 0F, 22F), rot(1.1F, -20F, 0F, 10F), rot(1.4F, 0F, 0F, 0F)))
            .addAnimation(FrostbittenModel.LEFT_ARM, rotation(
                    rot(0F, 0F, 0F, 0F), rot(0.8F, 30F, 0F, -20F), rot(1.0F, 30F, 0F, -22F), rot(1.1F, -20F, 0F, -10F), rot(1.4F, 0F, 0F, 0F)))
            .addAnimation(FrostbittenModel.BODY, scaling(
                    scale(0F, 1F, 1F, 1F), scale(1.0F, 1.08F, 1.02F, 1.15F), scale(1.15F, 1F, 1F, 1F)))
            .build();

    public static final AnimationDefinition SEAL = clip(1.2F)
            .addAnimation(FrostbittenModel.RIGHT_ARM, rotation(
                    rot(0F, 0F, 0F, 0F), rot(0.9F, -170F, 0F, 15F), rot(1.0F, -40F, 0F, 5F, true), rot(1.2F, 0F, 0F, 0F)))
            .addAnimation(FrostbittenModel.LEFT_ARM, rotation(
                    rot(0F, 0F, 0F, 0F), rot(0.9F, -170F, 0F, -15F), rot(1.0F, -40F, 0F, -5F, true), rot(1.2F, 0F, 0F, 0F)))
            .addAnimation(FrostbittenModel.BODY, rotation(
                    rot(0F, 0F, 0F, 0F), rot(0.9F, -8F, 0F, 0F), rot(1.0F, 15F, 0F, 0F, true), rot(1.2F, 0F, 0F, 0F)))
            .addAnimation(FrostbittenModel.HEAD, rotation(
                    rot(0F, 0F, 0F, 0F), rot(0.9F, -20F, 0F, 0F), rot(1.0F, 15F, 0F, 0F, true), rot(1.2F, 0F, 0F, 0F)))
            .build();

    private FrostbittenAnimations() {
    }
}
