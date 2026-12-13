package com.flameforge.essentialcraft5.entity.mob.hoanna;

import com.flameforge.essentialcraft5.EssentialCraft5;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.event.entity.ProjectileImpactEvent;
import net.neoforged.bus.api.EventPriority;
import net.neoforged.bus.api.SubscribeEvent;
import net.minecraft.world.phys.EntityHitResult;

// 排在 LOW，别的模组已经取消了的不碰。
// 取消只跳过这一刻、弹射物接着飞，下一刻还贴着会再发一次事件；穿不穿过按 UUID 定死，所以照样穿过。
@EventBusSubscriber(modid = EssentialCraft5.MODID)
public final class HoannaNativesCEvents {

    private HoannaNativesCEvents() {
    }

    @SubscribeEvent(priority = EventPriority.LOW)
    public static void hoannaNativesCProjectileImpact(ProjectileImpactEvent event) {
        if (event.isCanceled() || !(event.getRayTraceResult() instanceof EntityHitResult hit) || !(hit.getEntity() instanceof CatacombRevenantEntity revenant)) {
            return;
        }
        if (revenant.passesThrough(event.getProjectile())) {
            event.setCanceled(true);
            revenant.showPhase(hit.getLocation());
        }
    }
}
