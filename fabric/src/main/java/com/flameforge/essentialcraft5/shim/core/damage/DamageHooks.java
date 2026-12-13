package com.flameforge.essentialcraft5.shim.core.damage;

import com.flameforge.essentialcraft5.event.damage.ECDamageHooks;
import com.flameforge.essentialcraft5.shim.common.damagesource.DamageContainer;
import com.flameforge.essentialcraft5.shim.core.ShimLoading;
import com.flameforge.essentialcraft5.shim.event.entity.living.LivingDamageEvent;
import com.flameforge.essentialcraft5.shim.event.entity.living.LivingIncomingDamageEvent;
import com.flameforge.essentialcraft5.shim.event.entity.living.LivingShieldBlockEvent;
import net.fabricmc.fabric.api.entity.event.v1.ServerLivingEntityEvents;
import net.fabricmc.fabric.api.event.Event;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.entity.LivingEntity;

public final class DamageHooks {
    private static final ResourceLocation ATTACK = ResourceLocation.fromNamespaceAndPath(ShimLoading.MOD_ID, "attack");

    private DamageHooks() {
    }

    public static void register() {
        ServerLivingEntityEvents.ALLOW_DAMAGE.addPhaseOrdering(Event.DEFAULT_PHASE, ATTACK);
        ServerLivingEntityEvents.ALLOW_DAMAGE.register(ATTACK, (entity, source, amount) -> {
            DamageContainer hit = ECDamageHooks.current(entity);
            return hit == null || !ShimLoading.GAME_BUS.post(new LivingIncomingDamageEvent(entity, hit)).isCanceled();
        });
    }

    public static boolean shield(LivingEntity entity, boolean blocked) {
        DamageContainer hit = ECDamageHooks.current(entity);
        if (hit == null) {
            return blocked;
        }
        // 未挡住也发，最终按 getBlocked 判断是否格挡。
        LivingShieldBlockEvent event = ShimLoading.GAME_BUS.post(new LivingShieldBlockEvent(entity, hit, blocked));
        hit.setBlockedDamage(event);
        return event.getBlocked();
    }

    public static void enter(LivingEntity entity, float amount) {
        DamageContainer hit = ECDamageHooks.current(entity);
        if (hit != null) {
            hit.setNewDamage(amount);
        }
    }

    public static float armorInput(LivingEntity entity, float amount) {
        DamageContainer hit = ECDamageHooks.current(entity);
        return hit == null ? amount : hit.getNewDamage();
    }

    public static void afterArmor(LivingEntity entity, float amount) {
        DamageContainer hit = ECDamageHooks.current(entity);
        if (hit != null) {
            hit.setReduction(DamageContainer.Reduction.ARMOR, hit.getNewDamage() - amount);
        }
    }

    public static float beforeAbsorption(LivingEntity entity, DamageContainer hit, float amount) {
        hit.setNewDamage(amount);
        float updated = ShimLoading.GAME_BUS.post(new LivingDamageEvent.Pre(entity, hit)).getNewDamage();
        // 原版还要扣一次黄心，返回扣减前的量，容器里留最终掉血量。
        hit.setReduction(DamageContainer.Reduction.ABSORPTION, Math.min(entity.getAbsorptionAmount(), updated));
        return updated;
    }

    public static void finish(LivingEntity entity, DamageContainer hit) {
        if (hit != null) {
            ShimLoading.GAME_BUS.post(new LivingDamageEvent.Post(entity, hit));
        }
    }
}
