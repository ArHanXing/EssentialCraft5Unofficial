package com.flameforge.essentialcraft5.client.model.mob.anim;

import net.minecraft.client.animation.AnimationChannel;
import net.minecraft.client.animation.AnimationDefinition;
import net.minecraft.client.animation.Keyframe;
import net.minecraft.client.animation.KeyframeAnimations;

// 时间单位秒、位移像素、转角度；默认 CATMULLROM 插值，最后一个参数传 true 是线性（砸下去那一下要硬）。
// 部位名写错原版只是不动、不报错，所以每个模型的部位名用常量。
public final class MobKeyframes {

    private MobKeyframes() {
    }

    public static AnimationDefinition.Builder clip(float seconds) {
        return AnimationDefinition.Builder.withLength(seconds);
    }

    public static AnimationDefinition.Builder loop(float seconds) {
        return AnimationDefinition.Builder.withLength(seconds).looping();
    }

    public static Keyframe pos(float time, float x, float y, float z) {
        return pos(time, x, y, z, false);
    }

    public static Keyframe pos(float time, float x, float y, float z, boolean linear) {
        return new Keyframe(time, KeyframeAnimations.posVec(x, y, z), interpolation(linear));
    }

    public static Keyframe rot(float time, float x, float y, float z) {
        return rot(time, x, y, z, false);
    }

    public static Keyframe rot(float time, float x, float y, float z, boolean linear) {
        return new Keyframe(time, KeyframeAnimations.degreeVec(x, y, z), interpolation(linear));
    }

    public static Keyframe scale(float time, float x, float y, float z) {
        return scale(time, x, y, z, false);
    }

    /** 缩放写倍数（1 = 原样），原版的 scaleVec 存的是差值，这里换算好 */
    public static Keyframe scale(float time, float x, float y, float z, boolean linear) {
        return new Keyframe(time, KeyframeAnimations.scaleVec(x, y, z), interpolation(linear));
    }

    public static AnimationChannel position(Keyframe... keyframes) {
        return new AnimationChannel(AnimationChannel.Targets.POSITION, keyframes);
    }

    public static AnimationChannel rotation(Keyframe... keyframes) {
        return new AnimationChannel(AnimationChannel.Targets.ROTATION, keyframes);
    }

    public static AnimationChannel scaling(Keyframe... keyframes) {
        return new AnimationChannel(AnimationChannel.Targets.SCALE, keyframes);
    }

    private static AnimationChannel.Interpolation interpolation(boolean linear) {
        return linear ? AnimationChannel.Interpolations.LINEAR : AnimationChannel.Interpolations.CATMULLROM;
    }
}
