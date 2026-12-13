package com.flameforge.essentialcraft5.effect;

import com.flameforge.essentialcraft5.registry.ECWind;
import net.minecraft.world.effect.MobEffect;
import net.minecraft.world.effect.MobEffectCategory;
import net.minecraft.world.effect.MobEffectInstance;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.ai.attributes.AttributeModifier;
import net.minecraft.world.entity.ai.attributes.Attributes;
import net.minecraft.world.phys.Vec3;
import org.jetbrains.annotations.Nullable;

// 原作每 tick 补一个同级的跳跃提升（每 tick 一个效果包，还多一个图标），这里改成在 LivingJumpEvent 加竖直速度、LivingFallEvent 少算摔落距离；
// 客户端也要加：玩家的移动由客户端算。
// 原作叠喝没有上限（每瓶 +2 分钟、等级 = 剩余时长 ÷ 8 分钟），这里封顶 III 级、60 分钟，可配置。
// 原作标成负面效果，这里是正面：提示不显示红字，清除负面效果时也不会清掉它。
public class ParanormalLightnessEffect extends MobEffect {

    /** 原作的修饰符 UUID */
    public static final String SPEED_MODIFIER_UUID = "91AEAA56-376B-4498-935B-2F7F68070636";
    /** 原作每级的移速加成（MULTIPLY_TOTAL） */
    public static final double SPEED_PER_LEVEL = 0.4D;
    /** 原版跳跃提升每级的起跳速度加成（LivingEntity#getJumpBoostPower） */
    public static final double JUMP_PER_LEVEL = 0.1D;
    /** 每喝一瓶加的时长（原作 2*60*20） */
    public static final int DRINK_TICKS = 2 * 60 * 20;
    /** 每多少剩余时长升一级（原作 8*60*20） */
    public static final int TICKS_PER_LEVEL = 8 * 60 * 20;

    public ParanormalLightnessEffect() {
        super(MobEffectCategory.BENEFICIAL, 0xFFFFCC);
        addAttributeModifier(Attributes.MOVEMENT_SPEED, SPEED_MODIFIER_UUID, SPEED_PER_LEVEL, AttributeModifier.Operation.MULTIPLY_TOTAL);
    }

    public static void drink(LivingEntity entity) {
        ParanormalLightnessEffect effect = ECWind.PARANORMAL_LIGHTNESS.get();
        MobEffectInstance next = next(entity.getEffect(effect), ECWind.Config.lightnessMaxLevel(), ECWind.Config.lightnessMaxMinutes() * 60 * 20);
        if (next == null) {
            return;
        }
        // 原作先删后加：等级按剩余时长重算，可能比现在低（原版 addEffect 不会把高等级换成低等级）
        entity.removeEffect(effect);
        entity.addEffect(next);
    }

    @Nullable
    public static MobEffectInstance next(@Nullable MobEffectInstance current, int maxLevel, int maxTicks) {
        ParanormalLightnessEffect effect = ECWind.PARANORMAL_LIGHTNESS.get();
        int cap = Math.max(DRINK_TICKS, maxTicks);
        int maxAmplifier = Math.max(0, maxLevel - 1);
        if (current == null) {
            return new MobEffectInstance(effect, Math.min(DRINK_TICKS, cap), 0, true, true);
        }
        if (current.isInfiniteDuration()) {
            return null;
        }
        int duration = Math.max(0, current.getDuration());
        int amplifier = Math.min(duration / TICKS_PER_LEVEL, maxAmplifier);
        int newDuration = (int) Math.min((long) duration + DRINK_TICKS, cap);
        return new MobEffectInstance(effect, newDuration, amplifier, true, true);
    }

    public static void applyJump(LivingEntity entity) {
        MobEffectInstance instance = entity.getEffect(ECWind.PARANORMAL_LIGHTNESS.get());
        if (instance != null) {
            Vec3 motion = entity.getDeltaMovement();
            entity.setDeltaMovement(motion.x, motion.y + JUMP_PER_LEVEL * (instance.getAmplifier() + 1), motion.z);
        }
    }

    public static float reduceFall(LivingEntity entity, float distance) {
        MobEffectInstance instance = entity.getEffect(ECWind.PARANORMAL_LIGHTNESS.get());
        return instance == null ? distance : Math.max(0F, distance - (instance.getAmplifier() + 1));
    }
}
