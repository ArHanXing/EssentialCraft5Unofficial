package com.flameforge.essentialcraft5.client;

import com.flameforge.essentialcraft5.EssentialCraft5;
import com.flameforge.essentialcraft5.client.render.ReactorRenderer;
import com.flameforge.essentialcraft5.registry.ECReactor;
import net.minecraftforge.api.distmarker.Dist;
import net.minecraftforge.client.event.EntityRenderersEvent;
import net.minecraftforge.client.event.ModelEvent;
import net.minecraftforge.eventbus.api.SubscribeEvent;
import net.minecraftforge.fml.common.Mod;

@Mod.EventBusSubscriber(modid = EssentialCraft5.MODID, bus = Mod.EventBusSubscriber.Bus.MOD, value = Dist.CLIENT)
public final class ReactorClient {

    private ReactorClient() {
    }

    @SubscribeEvent
    public static void reactorRenderers(EntityRenderersEvent.RegisterRenderers event) {
        event.registerBlockEntityRenderer(ECReactor.REACTOR_BE.get(), ReactorRenderer::new);
    }

    /** 浮球的 OBJ 不属于任何方块状态，要单独登记才会被烘焙 */
    @SubscribeEvent
    public static void reactorModels(ModelEvent.RegisterAdditional event) {
        event.register(ReactorRenderer.SPHERE);
    }
}
