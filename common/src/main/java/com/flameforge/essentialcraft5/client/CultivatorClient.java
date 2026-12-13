package com.flameforge.essentialcraft5.client;

import com.flameforge.essentialcraft5.EssentialCraft5;
import com.flameforge.essentialcraft5.blockentity.MagicalCultivatorBlockEntity;
import com.flameforge.essentialcraft5.client.guide.Figures;
import com.flameforge.essentialcraft5.client.guide.GuideRecipeViews;
import com.flameforge.essentialcraft5.client.guide.RecipeView;
import com.flameforge.essentialcraft5.client.render.MagicalCultivatorRenderer;
import com.flameforge.essentialcraft5.client.screen.MagicalCultivatorScreen;
import com.flameforge.essentialcraft5.config.ECConfig;
import com.flameforge.essentialcraft5.recipe.CultivatorRecipe;
import com.flameforge.essentialcraft5.registry.ECCultivator;
import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.MutableComponent;
import net.neoforged.api.distmarker.Dist;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.client.event.EntityRenderersEvent;
import net.neoforged.neoforge.client.event.RegisterMenuScreensEvent;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.event.lifecycle.FMLClientSetupEvent;

import java.util.ArrayList;
import java.util.List;

// JEI 的栽培器分类和研究手册用同一份说明文字（notes）
@EventBusSubscriber(modid = EssentialCraft5.MODID, bus = EventBusSubscriber.Bus.MOD, value = Dist.CLIENT)
public final class CultivatorClient {

    private static final String KEY = "gui.essentialcraft5.magical_cultivator.recipe.";

    private CultivatorClient() {
    }

    @SubscribeEvent
    public static void cultivatorMenuScreens(RegisterMenuScreensEvent event) {
        event.register(ECCultivator.MAGICAL_CULTIVATOR_MENU.get(), MagicalCultivatorScreen::new);
    }

    @SubscribeEvent
    public static void cultivatorClientSetup(FMLClientSetupEvent event) {
        GuideRecipeViews.register(ECCultivator.CULTIVATOR.get(), CultivatorClient::view);
    }

    @SubscribeEvent
    public static void cultivatorRenderers(EntityRenderersEvent.RegisterRenderers event) {
        event.registerBlockEntityRenderer(ECCultivator.MAGICAL_CULTIVATOR_BE.get(), MagicalCultivatorRenderer::new);
    }

    public static RecipeView view(CultivatorRecipe recipe) {
        RecipeView.Builder builder = RecipeView.builder()
                .station(ECCultivator.MAGICAL_CULTIVATOR.get())
                .input(recipe.input(), recipe.maxPlants());
        for (CultivatorRecipe.Output output : recipe.outputs()) {
            builder.output(output.display());
        }
        for (Component note : notes(recipe)) {
            builder.note(note);
        }
        return builder.build();
    }

    // 第一行也用在 compact 转化表里
    public static List<Component> notes(CultivatorRecipe recipe) {
        List<Component> lines = new ArrayList<>();
        // 时长和每株 MRU 乘上全局倍率，和机器真正用的数一致（通用路线的说明页同样）
        lines.add(round(recipe.ticks(), recipe.mruPerPlant(), recipe.maxPlants()));
        if (!recipe.outputs().isEmpty()) {
            MutableComponent pieces = Component.empty();
            boolean first = true;
            for (CultivatorRecipe.Output output : recipe.outputs()) {
                if (!first) {
                    pieces.append(Component.translatable(KEY + "sep"));
                }
                first = false;
                pieces.append(piece(output));
            }
            lines.add(Component.translatable(KEY + "per_plant", pieces));
        }
        lines.add(Component.translatable(KEY + (recipe.needsWater() ? "water" : "no_water"))
                .append(" · ")
                .append(Component.translatable(KEY + (recipe.bonemeal() ? "bonemeal" : "no_bonemeal"))));
        return lines;
    }

    public static Component round(int ticks, int mruPerPlant, int maxPlants) {
        int shown = MagicalCultivatorBlockEntity.roundTicks(ticks, ECConfig.get(MagicalCultivatorBlockEntity.Config.timeMultiplier), false, 1.0D);
        long mru = MagicalCultivatorBlockEntity.roundCost(mruPerPlant, 1, ECConfig.get(MagicalCultivatorBlockEntity.Config.mruMultiplier));
        return Component.translatable(KEY + "round", duration(shown), Figures.whole(mru), maxPlants);
    }

    public static Component piece(CultivatorRecipe.Output output) {
        Component name = output.item().getDescription();
        Component amount = output.min() == output.max()
                ? Component.literal(Integer.toString(output.max()))
                : Component.translatable(KEY + "range", output.min(), output.max());
        if (output.chance() < 1F) {
            return Component.translatable(KEY + "piece_chance", name, amount, Figures.number(output.chance() * 100F) + "%");
        }
        return Component.translatable(KEY + "piece", name, amount);
    }

    public static Component duration(int ticks) {
        if (ticks >= 1200 && ticks % 1200 == 0) {
            return Component.translatable("gui.essentialcraft5.magical_cultivator.minutes", ticks / 1200);
        }
        return Component.translatable("gui.essentialcraft5.magical_cultivator.seconds", Figures.number(ticks / 20F));
    }
}
