package com.flameforge.essentialcraft5.shim.core.damage;

import com.flameforge.essentialcraft5.registry.ECGuns;
import com.flameforge.essentialcraft5.shim.core.ShimLoading;
import com.flameforge.essentialcraft5.shim.event.entity.living.LivingAttackEvent;
import com.flameforge.essentialcraft5.shim.event.entity.living.LivingDamageEvent;
import com.flameforge.essentialcraft5.shim.event.entity.living.LivingHurtEvent;
import com.flameforge.essentialcraft5.shim.event.entity.living.ShieldBlockEvent;
import net.fabricmc.fabric.api.entity.event.v1.ServerLivingEntityEvents;
import net.fabricmc.fabric.api.event.Event;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.tags.DamageTypeTags;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.effect.MobEffects;
import net.minecraft.world.entity.LivingEntity;

public final class DamageHooks {
    private static final ResourceLocation ATTACK = new ResourceLocation(ShimLoading.MOD_ID, "attack");

    private DamageHooks() {
    }

    public static void register() {
        // 默认阶段已经拦下的攻击不能触发命中效果。
        ServerLivingEntityEvents.ALLOW_DAMAGE.addPhaseOrdering(Event.DEFAULT_PHASE, ATTACK);
        ServerLivingEntityEvents.ALLOW_DAMAGE.register(ATTACK, (entity, source, amount) ->
                !ShimLoading.GAME_BUS.post(new LivingAttackEvent(entity, source, amount)));
    }

    public static void zeroRay(ServerPlayer player, DamageSource source) {
        if (source.is(ECGuns.MRU_RAY) && !(source.is(DamageTypeTags.IS_FIRE) && player.hasEffect(MobEffects.FIRE_RESISTANCE))) {
            ServerLivingEntityEvents.ALLOW_DAMAGE.invoker().allowDamage(player, source, 0F);
        }
    }

    public static ShieldBlockEvent shield(LivingEntity entity, DamageSource source, float amount) {
        ShieldBlockEvent event = new ShieldBlockEvent(entity, source, amount);
        ShimLoading.GAME_BUS.post(event);
        return event;
    }

    public static float beforeArmor(LivingEntity entity, DamageSource source, float amount) {
        LivingHurtEvent event = new LivingHurtEvent(entity, source, amount);
        return ShimLoading.GAME_BUS.post(event) ? 0F : event.getAmount();
    }

    public static float afterAbsorption(LivingEntity entity, DamageSource source, float amount) {
        LivingDamageEvent event = new LivingDamageEvent(entity, source, amount);
        return ShimLoading.GAME_BUS.post(event) ? 0F : event.getAmount();
    }
}
