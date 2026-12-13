package com.flameforge.essentialcraft5.entity;

import com.flameforge.essentialcraft5.EssentialCraft5;
import com.flameforge.essentialcraft5.item.HoloDecoyProjectorItem;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.Mob;
import net.minecraft.world.entity.player.Player;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.event.entity.living.LivingChangeTargetEvent;
import net.neoforged.neoforge.event.entity.living.LivingDeathEvent;
import net.neoforged.neoforge.event.entity.player.PlayerEvent;
import net.neoforged.neoforge.event.server.ServerStoppedEvent;
import net.neoforged.bus.api.EventPriority;
import net.neoforged.bus.api.SubscribeEvent;

// 类名带模块前缀：和同包别的 Events 撞名会静默失效
// LivingChangeTargetEvent 排在 LOW：别的监听已经把目标换成不是玩家的（比如 ψ 指环换成了别的怪）就不管
// 投影仪冷却在登录、从末地回来时补回，死亡重生时清掉
@EventBusSubscriber(modid = EssentialCraft5.MODID)
public final class HoloDecoyEvents {

    private HoloDecoyEvents() {
    }

    @SubscribeEvent(priority = EventPriority.LOW)
    public static void decoyChangeTarget(LivingChangeTargetEvent event) {
        if (HoloDecoyEntity.noneActive()) {
            return;
        }
        LivingEntity entity = event.getEntity();
        if (!(event.getNewAboutToBeSetTarget() instanceof Player target) || !(entity instanceof Mob mob) || entity.level().isClientSide) {
            return;
        }
        HoloDecoyEntity decoy = HoloDecoyEntity.lureFor(mob, target);
        if (decoy != null) {
            event.setNewAboutToBeSetTarget(decoy);
        }
    }

    @SubscribeEvent
    public static void decoyOwnerLoggedOut(PlayerEvent.PlayerLoggedOutEvent event) {
        dismiss(event.getEntity());
    }

    @SubscribeEvent
    public static void decoyOwnerChangedDimension(PlayerEvent.PlayerChangedDimensionEvent event) {
        dismiss(event.getEntity());
    }

    @SubscribeEvent(priority = EventPriority.LOWEST)
    public static void decoyOwnerDied(LivingDeathEvent event) {
        if (!event.isCanceled() && event.getEntity() instanceof Player player) {
            dismiss(player);
        }
    }

    @SubscribeEvent
    public static void decoyCooldownLogin(PlayerEvent.PlayerLoggedInEvent event) {
        HoloDecoyProjectorItem.restoreCooldown(event.getEntity());
    }

    // 从末地回来换了新的玩家对象，物品冷却没了
    @SubscribeEvent
    public static void decoyCooldownRespawn(PlayerEvent.PlayerRespawnEvent event) {
        Player player = event.getEntity();
        if (player.level().isClientSide) {
            return;
        }
        if (event.isEndConquered()) {
            HoloDecoyProjectorItem.restoreCooldown(player);
        } else {
            HoloDecoyProjectorItem.clearReady(player);
        }
    }

    @SubscribeEvent
    public static void decoyServerStopped(ServerStoppedEvent event) {
        HoloDecoyEntity.clearAll();
    }

    private static void dismiss(Player player) {
        if (!player.level().isClientSide && !HoloDecoyEntity.noneActive()) {
            HoloDecoyEntity.dismiss(player);
        }
    }
}
