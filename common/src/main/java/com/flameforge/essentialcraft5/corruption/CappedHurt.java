package com.flameforge.essentialcraft5.corruption;

import com.flameforge.essentialcraft5.EssentialCraft5;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.entity.LivingEntity;
import net.neoforged.fml.common.EventBusSubscriber;
import com.flameforge.essentialcraft5.event.damage.DamageStages;
import net.neoforged.neoforge.event.entity.living.LivingDamageEvent;
import net.neoforged.neoforge.event.entity.living.LivingDeathEvent;
import net.neoforged.bus.api.EventPriority;
import net.neoforged.bus.api.SubscribeEvent;

import java.util.ArrayDeque;
import java.util.Iterator;
import java.util.function.ToDoubleFunction;

// 只在 hurt 前按当时的生命算好不够，别的模组在受伤事件里还会加成；所以在 LivingDamageEvent.Pre LOWEST 里认出同一个伤害源实例再夹。
// LOWEST 不保证是最后一个，再兜一道：受上限的这一下还是打死了人，就取消死亡、设回 1 点。
@EventBusSubscriber(modid = EssentialCraft5.MODID)
public final class CappedHurt {

    private record Frame(LivingEntity target, DamageSource source, ToDoubleFunction<LivingEntity> cap) {
    }

    private static final ArrayDeque<Frame> FRAMES = new ArrayDeque<>();

    private CappedHurt() {
    }

    /**
     * 用 source 打 target 一下 amount，这一下真正扣的血不超过 cap（在 {@code LivingDamageEvent} 里对受伤者现算，小于 0 按 0）。
     *
     * @return {@code hurt} 的返回值（被拦下、无敌帧里时是 false）
     */
    public static boolean hurt(LivingEntity target, DamageSource source, float amount, ToDoubleFunction<LivingEntity> cap) {
        Frame frame = new Frame(target, source, cap);
        FRAMES.push(frame);
        try {
            return target.hurt(source, amount);
        } finally {
            FRAMES.removeFirstOccurrence(frame);
        }
    }

    public static boolean hurtAtMostHalf(LivingEntity target, DamageSource source, float amount) {
        float limit = target.getHealth() * 0.5F;
        return hurt(target, source, amount, entity -> limit);
    }

    public static boolean hurtLeavingOne(LivingEntity target, DamageSource source, float amount) {
        return hurt(target, source, amount, entity -> leavingOne(entity.getHealth()));
    }

    // 生命 ≥ 2^24 时 float 减 1 会舍入回生命本身，一下就打到 0；这时取比生命小的最大 float
    public static float leavingOne(float health) {
        float cap = health - 1F;
        return cap < health ? cap : Math.nextDown(health);
    }

    @SubscribeEvent(priority = EventPriority.LOWEST)
    public static void onCappedHurtDamage(LivingDamageEvent.Pre event) {
        if (FRAMES.isEmpty()) {
            return;
        }
        // 从最里层（最近压进来的）往外找
        for (Iterator<Frame> it = FRAMES.iterator(); it.hasNext(); ) {
            Frame frame = it.next();
            if (frame.target == event.getEntity() && frame.source == event.getSource()) {
                float limit = (float) Math.max(0D, frame.cap.applyAsDouble(event.getEntity()));
                if (DamageStages.afterAbsorption(event) > limit) {
                    DamageStages.setAfterAbsorption(event, limit);
                }
                return;
            }
        }
    }

    @SubscribeEvent(priority = EventPriority.HIGHEST)
    public static void onCappedHurtDeath(LivingDeathEvent event) {
        if (FRAMES.isEmpty()) {
            return;
        }
        LivingEntity entity = event.getEntity();
        for (Frame frame : FRAMES) {
            if (frame.target == entity && frame.source == event.getSource()) {
                event.setCanceled(true);
                entity.setHealth(1F);
                return;
            }
        }
    }
}
