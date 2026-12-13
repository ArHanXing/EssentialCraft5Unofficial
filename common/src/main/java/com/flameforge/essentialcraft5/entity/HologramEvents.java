package com.flameforge.essentialcraft5.entity;

import com.flameforge.essentialcraft5.EssentialCraft5;
import com.flameforge.essentialcraft5.entity.boss.BossRules;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.MobSpawnType;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.event.entity.living.FinalizeSpawnEvent;
import com.flameforge.essentialcraft5.event.damage.DamageStages;
import net.neoforged.neoforge.event.entity.living.LivingDamageEvent;
import net.neoforged.neoforge.event.entity.living.LivingDeathEvent;
import net.neoforged.bus.api.EventPriority;
import net.neoforged.bus.api.SubscribeEvent;

// 刷怪笼来的一律取消：刷怪蛋点刷怪笼本来不改类型，挡的是命令、结构 NBT 改出来的；不带 NBT 的 /summon 是管理员的指令，不拦
// 收已取消的事件：FinalizeSpawn 被取消只表示跳过 finalizeSpawn，实体照样生成，所以判 isSpawnCancelled() 不判 isCanceled()
// 单次封顶在 LivingDamageEvent LOWEST 再夹一次：它是扣血前最后一个事件，混合端的伤害事件夹在 Hurt 和 Damage 之间，两端都管用
// 同在 LOWEST、登记得比本模组晚的监听和直接 setHealth 的仍绕得过去，事件层只能做到这里
@EventBusSubscriber(modid = EssentialCraft5.MODID)
public final class HologramEvents {

    private HologramEvents() {
    }

    @SubscribeEvent(priority = EventPriority.LOW, receiveCanceled = true)
    public static void onHologramFinalizeSpawn(FinalizeSpawnEvent event) {
        if (!(event.getEntity() instanceof HologramEntity hologram) || event.isSpawnCancelled()) {
            return;
        }
        MobSpawnType type = event.getSpawnType();
        if (type == MobSpawnType.SPAWNER) {
            event.setSpawnCancelled(true);
            return;
        }
        if (type == MobSpawnType.SPAWN_EGG || type == MobSpawnType.DISPENSER) {
            ServerLevel level = event.getLevel().getLevel();
            if (!hologram.allowedIn(level) || HologramEntity.anyNearby(level, hologram.position())) {
                event.setSpawnCancelled(true);
                return;
            }
        }
        hologram.applyConfiguredHealth();
    }

    @SubscribeEvent(priority = EventPriority.LOWEST)
    public static void onHologramDamageCap(LivingDamageEvent.Pre event) {
        if (!(event.getEntity() instanceof HologramEntity hologram) || BossRules.unblockable(event.getEntity(), event.getSource())) {
            return;
        }
        float cap = hologram.damageCap();
        if (cap > 0F && DamageStages.afterAbsorption(event) > cap) {
            DamageStages.setAfterAbsorption(event, cap);
        }
    }

    // 不收已取消的：被别的模组救回来的不算死
    @SubscribeEvent(priority = EventPriority.LOWEST)
    public static void onHologramFighterDeath(LivingDeathEvent event) {
        if (event.getEntity() instanceof ServerPlayer player) {
            HologramEntity.forgetFighter(player.getUUID());
        }
    }
}
