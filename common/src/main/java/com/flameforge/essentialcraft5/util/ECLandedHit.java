package com.flameforge.essentialcraft5.util;

import com.flameforge.essentialcraft5.event.damage.DamageStages;
import net.neoforged.neoforge.common.damagesource.DamageContainer;
import net.neoforged.neoforge.event.entity.living.LivingDamageEvent;

// 黄心整下吃掉的一下最终掉血是 0，可它确实打中了，所以要连伤害吸收一起看。
// Pre 发在扣伤害吸收之前，数值里含着会被吃掉的部分；Post 发在掉血之后，吃掉的量单独记在 ABSORPTION 那一项。只读的挂 Post，要在扣血前夹数的在 Pre 里问。
public final class ECLandedHit {

    private static final float ABSORPTION_EPS = 1.0E-4F;

    private ECLandedHit() {
    }

    public static boolean landed(LivingDamageEvent.Post event) {
        return event.getNewDamage() > 0F || absorbed(event) > 0F;
    }

    public static float absorbed(LivingDamageEvent.Post event) {
        float eaten = event.getReduction(DamageContainer.Reduction.ABSORPTION);
        return eaten > ABSORPTION_EPS && Float.isFinite(eaten) ? eaten : 0F;
    }

    // 按此刻的伤害吸收算，之后的监听器再改数值不算在内
    public static boolean landed(LivingDamageEvent.Pre event) {
        return DamageStages.afterAbsorption(event) > 0F || absorbed(event) > 0F;
    }

    public static float absorbed(LivingDamageEvent.Pre event) {
        float eaten = DamageStages.absorbed(event);
        return eaten > ABSORPTION_EPS && Float.isFinite(eaten) ? eaten : 0F;
    }
}
