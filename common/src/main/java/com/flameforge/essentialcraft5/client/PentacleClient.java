package com.flameforge.essentialcraft5.client;

import com.flameforge.essentialcraft5.EssentialCraft5;
import com.flameforge.essentialcraft5.client.render.MithrilineCrystalPillarRenderer;
import com.flameforge.essentialcraft5.client.render.PlayerPentacleRenderer;
import com.flameforge.essentialcraft5.client.screen.PlayerPentacleScreen;
import com.flameforge.essentialcraft5.registry.ECPentacle;
import net.minecraft.client.resources.model.ModelResourceLocation;
import net.minecraft.resources.ResourceLocation;
import net.neoforged.api.distmarker.Dist;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.client.event.EntityRenderersEvent;
import net.neoforged.neoforge.client.event.ModelEvent;
import net.neoforged.neoforge.client.event.RegisterMenuScreensEvent;
import net.neoforged.bus.api.SubscribeEvent;

@EventBusSubscriber(modid = EssentialCraft5.MODID, bus = EventBusSubscriber.Bus.MOD, value = Dist.CLIENT)
public final class PentacleClient {

    // 米斯莱柱的 OBJ 配淡青 MTL，模型 JSON 由 datagen 随方块生成
    public static final ResourceLocation PALE_CRYSTAL_MODEL = EssentialCraft5.id("block/pale_crystal_pillar_floating");

    private PentacleClient() {
    }

    @SubscribeEvent
    public static void pentacleMenuScreens(RegisterMenuScreensEvent event) {
        event.register(ECPentacle.PLAYER_PENTACLE_MENU.get(), PlayerPentacleScreen::new);
    }

    @SubscribeEvent
    public static void pentacleRenderers(EntityRenderersEvent.RegisterRenderers event) {
        event.registerBlockEntityRenderer(ECPentacle.PLAYER_PENTACLE_BE.get(), PlayerPentacleRenderer::new);
        event.registerBlockEntityRenderer(ECPentacle.PALE_CRYSTAL_PILLAR_BE.get(),
                context -> new MithrilineCrystalPillarRenderer(context, PALE_CRYSTAL_MODEL));
    }

    /** BER 画的 OBJ 水晶不属于任何方块状态，要单独登记才会被烘焙 */
    @SubscribeEvent
    public static void pentacleModels(ModelEvent.RegisterAdditional event) {
        event.register(ModelResourceLocation.standalone(PALE_CRYSTAL_MODEL));
    }
}
