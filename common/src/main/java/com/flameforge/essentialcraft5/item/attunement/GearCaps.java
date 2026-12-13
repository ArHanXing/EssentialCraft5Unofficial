package com.flameforge.essentialcraft5.item.attunement;

import com.flameforge.essentialcraft5.entity.boss.ECBoss;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.player.Player;
import net.neoforged.neoforge.common.Tags;
import org.jetbrains.annotations.Nullable;

import java.util.function.Predicate;

// 只管本模组自己那一份，别的模组的倍数照常在外面乘、不碰：叠起来也只是「本模组 ×2 封顶 × 别人的」，不会连乘爆掉。
public final class GearCaps {

    public enum TargetClass {
        MOB, BOSS, PLAYER
    }

    @Nullable
    private static volatile Predicate<EntityType<?>> testBossOverride;

    private GearCaps() {
    }

    public static TargetClass targetClass(@Nullable Entity target) {
        if (target instanceof Player) {
            return TargetClass.PLAYER;
        }
        if (target instanceof LivingEntity living && isBoss(living)) {
            return TargetClass.BOSS;
        }
        return TargetClass.MOB;
    }

    public static boolean isBoss(LivingEntity entity) {
        Predicate<EntityType<?>> override = testBossOverride;
        if (override != null && override.test(entity.getType())) {
            return true;
        }
        return entity instanceof ECBoss || entity.getType().is(Tags.EntityTypes.BOSSES);
    }

    // 同一段同步代码里设、测、置回
    public static void setTestBossOverride(@Nullable Predicate<EntityType<?>> override) {
        testBossOverride = override;
    }

    public static double poolCap(TargetClass target) {
        return Math.max(0D, switch (target) {
            case MOB -> GearGrowthConfig.poolMob();
            case BOSS -> GearGrowthConfig.poolBoss();
            case PLAYER -> GearGrowthConfig.poolPlayer();
        });
    }

    public static double reductionCap(@Nullable Entity attacker, LivingEntity victim) {
        boolean pvp = attacker instanceof Player && attacker != victim;
        return Math.max(0D, Math.min(0.95D, pvp ? GearGrowthConfig.reductionCapPlayer() : GearGrowthConfig.reductionCap()));
    }

    public static double armorPenCap(@Nullable Entity target) {
        return Math.max(0D, Math.min(1D, target instanceof Player ? GearGrowthConfig.armorPenCapPlayer() : GearGrowthConfig.armorPenCap()));
    }

    public static double cooldownCap() {
        return Math.max(0D, Math.min(0.9D, GearGrowthConfig.cooldownReductionCap()));
    }

    public static int reducedCooldown(int base, double cdr) {
        if (base <= 0 || !(cdr > 0D)) {
            return Math.max(0, base);
        }
        return Math.max(0, (int) Math.round(base * (1D - Math.min(cdr, cooldownCap()))));
    }

    public static double dodgeCap(@Nullable Entity attacker) {
        return Math.max(0D, Math.min(1D, attacker instanceof Player ? GearGrowthConfig.dodgeCapPlayer() : GearGrowthConfig.dodgeCap()));
    }
}
