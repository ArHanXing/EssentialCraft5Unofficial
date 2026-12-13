package com.flameforge.essentialcraft5.client;

import com.flameforge.essentialcraft5.EssentialCraft5;
import com.flameforge.essentialcraft5.client.guide.GuideRecipeViews;
import com.flameforge.essentialcraft5.client.guide.RecipeView;
import com.flameforge.essentialcraft5.client.render.MithrilineCrystalPillarRenderer;
import com.flameforge.essentialcraft5.client.screen.MithrilineFurnaceScreen;
import com.flameforge.essentialcraft5.espe.ESPEStorage;
import com.flameforge.essentialcraft5.recipe.MithrilineFurnaceRecipe;
import com.flameforge.essentialcraft5.registry.ECMithriline;
import net.minecraft.client.resources.model.ModelResourceLocation;
import net.minecraft.network.chat.Component;
import net.neoforged.api.distmarker.Dist;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.client.event.EntityRenderersEvent;
import net.neoforged.neoforge.client.event.ModelEvent;
import net.neoforged.neoforge.client.event.RegisterMenuScreensEvent;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.event.lifecycle.FMLClientSetupEvent;

@EventBusSubscriber(modid = EssentialCraft5.MODID, bus = EventBusSubscriber.Bus.MOD, value = Dist.CLIENT)
public final class MithrilineClient {

    private MithrilineClient() {
    }

    @SubscribeEvent
    public static void mithrilineMenuScreens(RegisterMenuScreensEvent event) {
        event.register(ECMithriline.MITHRILINE_FURNACE_MENU.get(), MithrilineFurnaceScreen::new);
    }

    @SubscribeEvent
    public static void clientSetup(FMLClientSetupEvent event) {
        GuideRecipeViews.register(ECMithriline.MITHRILINE_FURNACE_TYPE.get(), (MithrilineFurnaceRecipe recipe) -> RecipeView.builder()
                .station(ECMithriline.MITHRILINE_FURNACE.get())
                .input(recipe.getInput(), recipe.getCount())
                .output(recipe.getResultItem(GuideRecipeViews.registryAccess()))
                .note(Component.translatable("gui.essentialcraft5.espe", ESPEStorage.format(recipe.getEspe())))
                .build());
    }

    @SubscribeEvent
    public static void registerRenderers(EntityRenderersEvent.RegisterRenderers event) {
        event.registerBlockEntityRenderer(ECMithriline.MITHRILINE_CRYSTAL_PILLAR_BE.get(), MithrilineCrystalPillarRenderer::new);
    }

    /** 水晶柱 BER 画的 OBJ 水晶不属于任何方块状态，要单独登记才会被烘焙 */
    @SubscribeEvent
    public static void registerModels(ModelEvent.RegisterAdditional event) {
        event.register(ModelResourceLocation.standalone(MithrilineCrystalPillarRenderer.MODEL));
    }
}
