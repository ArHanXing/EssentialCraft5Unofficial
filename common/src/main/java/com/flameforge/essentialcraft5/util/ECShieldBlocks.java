package com.flameforge.essentialcraft5.util;

import com.flameforge.essentialcraft5.EssentialCraft5;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.entity.LivingEntity;
import net.minecraftforge.event.TickEvent;
import net.minecraftforge.event.entity.living.ShieldBlockEvent;
import net.minecraftforge.event.server.ServerStoppedEvent;
import net.minecraftforge.eventbus.api.EventPriority;
import net.minecraftforge.eventbus.api.SubscribeEvent;
import net.minecraftforge.fml.common.Mod;

import java.util.List;
import java.util.concurrent.CopyOnWriteArrayList;

// 两种环境举盾结算时机不同：纯 Forge 挡满时不发 LivingDamageEvent；混合端在 LivingHurtEvent 之后才算盾牌，挡满照样发 LivingDamageEvent(0)。
// 到 LivingDamageEvent 时也不能现查 isDamageSourceBlocked：混合端之前已经调过 blockUsingShield，斧子当场打掉盾牌，isBlocking() 已经是 false。
// 所以认 ShieldBlockEvent（两种环境里都在 blockUsingShield 之前），LOWEST、不收已取消的；只挡一部分的不算整下挡掉。
// 在 LivingDamageEvent 里调 fullyShielded，不用按环境分支。
@Mod.EventBusSubscriber(modid = EssentialCraft5.MODID)
public final class ECShieldBlocks {

    // 正常只有 0~2 条
    public static final int MAX = 256;

    private record Blocked(LivingEntity entity, DamageSource source, long tick) {
    }

    private static final List<Blocked> BLOCKED = new CopyOnWriteArrayList<>();

    private ECShieldBlocks() {
    }

    @SubscribeEvent(priority = EventPriority.LOWEST)
    public static void onECShieldBlockRecord(ShieldBlockEvent event) {
        LivingEntity entity = event.getEntity();
        if (entity.level().isClientSide || event.getBlockedDamage() < event.getOriginalBlockedDamage()) {
            return;
        }
        if (BLOCKED.size() >= MAX) {
            BLOCKED.remove(0);
        }
        BLOCKED.add(new Blocked(entity, event.getDamageSource(), entity.level().getGameTime()));
    }

    public static boolean fullyShielded(LivingEntity target, DamageSource source, float amount) {
        if (amount > 0F || BLOCKED.isEmpty()) {
            return false;
        }
        long now = target.level().getGameTime();
        for (Blocked blocked : BLOCKED) {
            if (blocked.entity() == target && blocked.source() == source && blocked.tick() == now) {
                return true;
            }
        }
        return false;
    }

    @SubscribeEvent
    public static void onECShieldBlocksServerTick(TickEvent.ServerTickEvent event) {
        if (event.phase == TickEvent.Phase.END && !BLOCKED.isEmpty()) {
            BLOCKED.clear();
        }
    }

    @SubscribeEvent
    public static void onECShieldBlocksStopped(ServerStoppedEvent event) {
        BLOCKED.clear();
    }
}
