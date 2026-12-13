package com.flameforge.essentialcraft5.event.damage;

import net.neoforged.neoforge.event.entity.living.LivingDamageEvent;

// Pre 发在吸收值之前；原来 LivingDamageEvent 看到、改的都是吸收后实际掉的血
public final class DamageStages {
    private DamageStages() {
    }

    public static float afterAbsorption(LivingDamageEvent.Pre event) {
        return Math.max(0F, event.getNewDamage() - Math.max(0F, event.getEntity().getAbsorptionAmount()));
    }

    public static float absorbed(LivingDamageEvent.Pre event) {
        return Math.min(Math.max(0F, event.getEntity().getAbsorptionAmount()), Math.max(0F, event.getNewDamage()));
    }

    // 设成 0 就是原来的取消：吸收值照扣、不掉血。只有往小改时和原来完全一样，
    // 吸收值比这一下还多又往大改时，多出来的会先吃吸收值（原来是直接掉血）
    public static void setAfterAbsorption(LivingDamageEvent.Pre event, float amount) {
        event.setNewDamage(absorbed(event) + Math.max(0F, amount));
    }
}
