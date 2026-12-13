package com.flameforge.essentialcraft5.entity;

import com.flameforge.essentialcraft5.EssentialCraft5;
import com.flameforge.essentialcraft5.gun.RayHitGate;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.entity.LivingEntity;
import net.minecraftforge.event.entity.living.LivingKnockBackEvent;
import net.minecraftforge.event.entity.living.ZombieEvent;
import net.minecraftforge.event.server.ServerStoppingEvent;
import net.minecraftforge.eventbus.api.Event;
import net.minecraftforge.eventbus.api.EventPriority;
import net.minecraftforge.eventbus.api.SubscribeEvent;
import net.minecraftforge.fml.common.Mod;
import org.jetbrains.annotations.Nullable;

// 伤害源带了攻击者，原版 hurt 会按攻击者方向推，领地模组在 LivingHurtEvent 拦下后也照样走到击退；原作本来不推，统一在这里拦
// 僵尸叫增援同理，LivingHurtEvent 才拦时 hurt 照样返回真；0 伤害探测一律拦，轨道打击只在没落下时拦。LOWEST：排最后别的 ALLOW 才盖不掉
// 蠹虫叫醒同伴在 LivingEntity.hurt 之前，早于一切伤害事件，拦不住
// 正在结算的目标按线程记，几个维度同时结算互不相干；可嵌套
@Mod.EventBusSubscriber(modid = EssentialCraft5.MODID)
public final class HoloStrikeEvents {

    private static final class Resolving {
        final LivingEntity target;
        final boolean probe;
        @Nullable
        RayHitGate.Watch watch;

        Resolving(LivingEntity target, boolean probe) {
            this.target = target;
            this.probe = probe;
        }
    }

    private static final ThreadLocal<Resolving> RESOLVING = new ThreadLocal<>();

    private HoloStrikeEvents() {
    }

    static RayHitGate.Watch strike(LivingEntity target, DamageSource source, float amount) {
        Resolving outer = RESOLVING.get();
        Resolving now = new Resolving(target, amount <= 0F);
        RESOLVING.set(now);
        try {
            return RayHitGate.observe(target, source, amount, watch -> now.watch = watch);
        } finally {
            if (outer == null) {
                RESOLVING.remove();
            } else {
                RESOLVING.set(outer);
            }
        }
    }

    @SubscribeEvent(priority = EventPriority.LOWEST)
    public static void onHoloStrikeSummonAid(ZombieEvent.SummonAidEvent event) {
        Resolving now = RESOLVING.get();
        if (now == null || event.getEntity() != now.target) {
            return;
        }
        // Zombie.hurt 在 super.hurt 返回以后才发这个事件，这时 LivingDamageEvent 已经发过（或者没发到），landed 是定论
        if (now.probe || now.watch == null || !now.watch.landed()) {
            event.setResult(Event.Result.DENY);
        }
    }

    @SubscribeEvent(priority = EventPriority.HIGHEST)
    public static void onHoloStrikeKnockBack(LivingKnockBackEvent event) {
        Resolving now = RESOLVING.get();
        if (now != null && event.getEntity() == now.target) {
            event.setCanceled(true);
        }
    }

    @SubscribeEvent
    public static void onHoloStrikeServerStopping(ServerStoppingEvent event) {
        RESOLVING.remove();
    }
}
