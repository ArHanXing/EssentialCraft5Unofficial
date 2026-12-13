package com.flameforge.essentialcraft5.client.model.mob.anim;

import net.minecraft.client.animation.AnimationDefinition;

import static com.flameforge.essentialcraft5.client.model.mob.anim.MobKeyframes.clip;
import static com.flameforge.essentialcraft5.client.model.mob.anim.MobKeyframes.pos;
import static com.flameforge.essentialcraft5.client.model.mob.anim.MobKeyframes.position;
import static com.flameforge.essentialcraft5.client.model.mob.anim.MobKeyframes.rot;
import static com.flameforge.essentialcraft5.client.model.mob.anim.MobKeyframes.rotation;
import static com.flameforge.essentialcraft5.client.model.mob.anim.MobKeyframes.scale;
import static com.flameforge.essentialcraft5.client.model.mob.anim.MobKeyframes.scaling;

// 时间按服务端出招节奏对齐：SLAM 前 1 秒蓄力对上 slam_warning_ticks 默认 20 刻，WHIP 第 0.5 秒甩出对上抬手 10 刻；HAMMER 的伤害出招时就结算了，动画只是跟上。
// 展示厅定格的关键姿势：待机、HAMMER 0.15 秒、SLAM 0.95 秒、WHIP 0.5 秒。
public final class MRUGolemAnimations {

    public static final AnimationDefinition HAMMER = clip(0.6F)
            .addAnimation("right_arm", rotation(
                    rot(0F, 0F, 0F, 0F),
                    rot(0.15F, -150F, 0F, 10F),
                    rot(0.32F, -25F, 0F, 0F),
                    rot(0.6F, 0F, 0F, 0F)))
            .addAnimation("body", rotation(
                    rot(0F, 0F, 0F, 0F),
                    rot(0.15F, -6F, -15F, 0F),
                    rot(0.32F, 14F, 12F, 0F),
                    rot(0.6F, 0F, 0F, 0F)))
            .build();

    public static final AnimationDefinition SLAM = clip(1.4F)
            .addAnimation("right_arm", rotation(
                    rot(0F, 0F, 0F, 0F),
                    rot(0.8F, -165F, 0F, 12F),
                    rot(0.95F, -170F, 0F, 12F),
                    rot(1.05F, -35F, 0F, 0F, true),
                    rot(1.4F, 0F, 0F, 0F)))
            .addAnimation("left_arm", rotation(
                    rot(0F, 0F, 0F, 0F),
                    rot(0.8F, -165F, 0F, -12F),
                    rot(0.95F, -170F, 0F, -12F),
                    rot(1.05F, -35F, 0F, 0F, true),
                    rot(1.4F, 0F, 0F, 0F)))
            .addAnimation("body", rotation(
                    rot(0F, 0F, 0F, 0F),
                    rot(0.8F, -14F, 0F, 0F),
                    rot(0.95F, -16F, 0F, 0F),
                    rot(1.05F, 26F, 0F, 0F, true),
                    rot(1.4F, 0F, 0F, 0F)))
            .addAnimation("waist", position(
                    pos(0F, 0F, 0F, 0F),
                    pos(0.8F, 0F, 1F, 0F),
                    pos(1.05F, 0F, -2.5F, 0F, true),
                    pos(1.4F, 0F, 0F, 0F)))
            .addAnimation("core", scaling(
                    scale(0F, 1F, 1F, 1F),
                    scale(0.9F, 1.45F, 1.45F, 1.45F),
                    scale(1.05F, 1F, 1F, 1F, true),
                    scale(1.4F, 1F, 1F, 1F)))
            .build();

    public static final AnimationDefinition WHIP = clip(0.8F)
            .addAnimation("left_arm", rotation(
                    rot(0F, 0F, 0F, 0F),
                    rot(0.4F, -50F, 20F, -70F),
                    rot(0.5F, -95F, -20F, 25F, true),
                    rot(0.8F, 0F, 0F, 0F)))
            .addAnimation("body", rotation(
                    rot(0F, 0F, 0F, 0F),
                    rot(0.4F, 0F, 22F, 0F),
                    rot(0.5F, 4F, -25F, 0F, true),
                    rot(0.8F, 0F, 0F, 0F)))
            .build();

    private MRUGolemAnimations() {
    }
}
