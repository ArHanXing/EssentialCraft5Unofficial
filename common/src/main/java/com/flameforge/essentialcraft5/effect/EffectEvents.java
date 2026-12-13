package com.flameforge.essentialcraft5.effect;

import com.flameforge.essentialcraft5.EssentialCraft5;
import com.flameforge.essentialcraft5.registry.ECEffects;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.effect.MobEffect;
import net.minecraft.world.entity.LivingEntity;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.event.entity.EntityTeleportEvent;
import net.neoforged.neoforge.event.entity.living.LivingHealEvent;
import com.flameforge.essentialcraft5.event.damage.ECLivingHurtEvent;
import net.neoforged.bus.api.EventPriority;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.neoforge.registries.DeferredHolder;
import org.jetbrains.annotations.Nullable;

// 效果身上有就生效，不管谁用什么加上的，所以按效果查、不按来源查。
// 腐蚀 HIGH 取消治疗，后面的监听器收不到；只拦得住走 LivingEntity#heal 的回血，直接 setHealth 的拦不住。
// 二分减伤排 HIGH，先于本模组 NORMAL 的 η 翻倍、ι 拆分和 LOW 的 MRU 盔甲减伤，相当于从源头减半；减治疗排 LOW，在别的模组改完治疗量之后。
// 锚定只拦三种瞬移事件（末影人、珍珠、紫颂果），指令、传送门、ECTeleport 发的基类事件都不管：拦的是瞬移，不是把人困住。
@EventBusSubscriber(modid = EssentialCraft5.MODID)
public final class EffectEvents {

    public static final float BISECTED_FACTOR = 0.5F;

    private EffectEvents() {
    }

    public static boolean has(@Nullable LivingEntity entity, DeferredHolder<MobEffect, ? extends MobEffect> effect) {
        return entity != null && effect.isBound() && entity.hasEffect(effect);
    }

    @SubscribeEvent(priority = EventPriority.HIGH)
    public static void onCorrosionHeal(LivingHealEvent event) {
        if (has(event.getEntity(), ECEffects.CORROSION)) {
            event.setCanceled(true);
        }
    }

    @SubscribeEvent(priority = EventPriority.HIGH)
    public static void onBisectedHurt(ECLivingHurtEvent event) {
        LivingEntity dealer = dealer(event.getSource());
        if (has(dealer, ECEffects.BISECTED)) {
            event.setAmount(event.getAmount() * BISECTED_FACTOR);
        }
    }

    @SubscribeEvent(priority = EventPriority.LOW)
    public static void onBisectedHeal(LivingHealEvent event) {
        if (has(event.getEntity(), ECEffects.BISECTED)) {
            event.setAmount(event.getAmount() * BISECTED_FACTOR);
        }
    }

    @Nullable
    public static LivingEntity dealer(DamageSource source) {
        if (source.getEntity() instanceof LivingEntity living) {
            return living;
        }
        return source.getEntity() == null && source.getDirectEntity() instanceof LivingEntity direct ? direct : null;
    }

    @SubscribeEvent(priority = EventPriority.HIGH)
    public static void onAnchoredEnderTeleport(EntityTeleportEvent.EnderEntity event) {
        if (has(event.getEntityLiving(), ECEffects.ANCHORED)) {
            event.setCanceled(true);
        }
    }

    @SubscribeEvent(priority = EventPriority.HIGH)
    public static void onAnchoredPearl(EntityTeleportEvent.EnderPearl event) {
        if (has(event.getPlayer(), ECEffects.ANCHORED)) {
            event.setCanceled(true);
        }
    }

    @SubscribeEvent(priority = EventPriority.HIGH)
    public static void onAnchoredChorus(EntityTeleportEvent.ChorusFruit event) {
        if (has(event.getEntityLiving(), ECEffects.ANCHORED)) {
            event.setCanceled(true);
        }
    }
}
