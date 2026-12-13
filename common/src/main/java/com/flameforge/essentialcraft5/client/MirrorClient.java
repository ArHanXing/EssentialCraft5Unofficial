package com.flameforge.essentialcraft5.client;

import com.flameforge.essentialcraft5.EssentialCraft5;
import com.flameforge.essentialcraft5.client.render.MagicalMirrorRenderer;
import com.flameforge.essentialcraft5.registry.ECMirror;
import net.minecraft.client.resources.model.ModelResourceLocation;
import net.neoforged.api.distmarker.Dist;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.client.event.EntityRenderersEvent;
import net.neoforged.neoforge.client.event.ModelEvent;
import net.neoforged.bus.api.SubscribeEvent;

@EventBusSubscriber(modid = EssentialCraft5.MODID, bus = EventBusSubscriber.Bus.MOD, value = Dist.CLIENT)
public final class MirrorClient {

    private MirrorClient() {
    }

    @SubscribeEvent
    public static void mirrorRenderers(EntityRenderersEvent.RegisterRenderers event) {
        event.registerBlockEntityRenderer(ECMirror.MAGICAL_MIRROR_BE.get(), MagicalMirrorRenderer::new);
    }

    /** BER 画的两份 OBJ 不属于任何方块状态，要单独登记才会被烘焙 */
    @SubscribeEvent
    public static void mirrorModels(ModelEvent.RegisterAdditional event) {
        event.register(ModelResourceLocation.standalone(MagicalMirrorRenderer.FRAME));
        event.register(ModelResourceLocation.standalone(MagicalMirrorRenderer.GLASS));
    }
}
