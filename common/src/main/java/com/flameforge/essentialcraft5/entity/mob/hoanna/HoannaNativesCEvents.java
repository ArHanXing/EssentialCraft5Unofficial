package com.flameforge.essentialcraft5.entity.mob.hoanna;

import com.flameforge.essentialcraft5.EssentialCraft5;
import net.minecraftforge.event.entity.ProjectileImpactEvent;
import net.minecraftforge.eventbus.api.EventPriority;
import net.minecraftforge.eventbus.api.SubscribeEvent;
import net.minecraftforge.fml.common.Mod;
import net.minecraft.world.phys.EntityHitResult;

// 排在 LOW，只改还是 DEFAULT 的结果，别的模组已经定了结果或者取消了的不碰。
// 箭把 SKIP_ENTITY 当成加进忽略名单；别的弹射物只跳过这一刻，下一刻再发一次事件，穿不穿过按 UUID 定死，所以照样穿过。
@Mod.EventBusSubscriber(modid = EssentialCraft5.MODID)
public final class HoannaNativesCEvents {

    private HoannaNativesCEvents() {
    }

    @SubscribeEvent(priority = EventPriority.LOW)
    public static void hoannaNativesCProjectileImpact(ProjectileImpactEvent event) {
        if (event.isCanceled() || event.getImpactResult() != ProjectileImpactEvent.ImpactResult.DEFAULT
                || !(event.getRayTraceResult() instanceof EntityHitResult hit) || !(hit.getEntity() instanceof CatacombRevenantEntity revenant)) {
            return;
        }
        if (revenant.passesThrough(event.getProjectile())) {
            event.setImpactResult(ProjectileImpactEvent.ImpactResult.SKIP_ENTITY);
            revenant.showPhase(hit.getLocation());
        }
    }
}
