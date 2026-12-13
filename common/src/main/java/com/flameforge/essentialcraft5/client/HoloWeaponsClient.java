package com.flameforge.essentialcraft5.client;

import com.flameforge.essentialcraft5.EssentialCraft5;
import com.flameforge.essentialcraft5.registry.ECHoloWeapons;
import net.minecraft.client.renderer.entity.ThrownItemRenderer;
import net.minecraftforge.api.distmarker.Dist;
import net.minecraftforge.client.event.EntityRenderersEvent;
import net.minecraftforge.eventbus.api.SubscribeEvent;
import net.minecraftforge.fml.common.Mod;

// 二分弹照原作画成一块魔力熔渣；遥控器的预览光柱原作是品红信标光柱，这里换成 OrbitalPreviewFx 的等离子光柱
@Mod.EventBusSubscriber(modid = EssentialCraft5.MODID, bus = Mod.EventBusSubscriber.Bus.MOD, value = Dist.CLIENT)
public final class HoloWeaponsClient {

    private HoloWeaponsClient() {
    }

    @SubscribeEvent
    public static void holoWeaponsRenderers(EntityRenderersEvent.RegisterRenderers event) {
        event.registerEntityRenderer(ECHoloWeapons.DIVIDER_PROJECTILE.get(), ThrownItemRenderer::new);
    }
}
