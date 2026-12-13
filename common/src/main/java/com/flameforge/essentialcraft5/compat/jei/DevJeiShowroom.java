package com.flameforge.essentialcraft5.compat.jei;

import com.flameforge.essentialcraft5.EssentialCraft5;
import com.flameforge.essentialcraft5.dev.DevShowroom;
import mezz.jei.api.constants.VanillaTypes;
import mezz.jei.api.recipe.IFocus;
import mezz.jei.api.recipe.IFocusFactory;
import mezz.jei.api.recipe.RecipeIngredientRole;
import mezz.jei.api.recipe.RecipeType;
import mezz.jei.api.runtime.IJeiRuntime;
import net.minecraft.client.Minecraft;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.core.registries.Registries;
import net.minecraft.world.item.EnchantedBookItem;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.enchantment.EnchantmentInstance;
import net.minecraft.world.item.enchantment.Enchantments;
import net.neoforged.neoforge.client.event.ClientTickEvent;
import net.neoforged.neoforge.common.NeoForge;

import java.util.List;
import java.util.function.Consumer;

// 只在开了 -PecShowroomJei 时由 EC5JeiPlugin#onRuntimeAvailable 挂上，平时不注册任何监听
final class DevJeiShowroom {

    /** 打开一页以后等这么多刻再拍（JEI 的页面第一帧要排版、物品图标要加载） */
    private static final int SETTLE = 30;

    private record Shot(String name, Consumer<IJeiRuntime> open) {
    }

    private static boolean started;
    private static IJeiRuntime runtime;
    private static int index = -1;
    private static int timer;

    private DevJeiShowroom() {
    }

    static void start(IJeiRuntime jei) {
        runtime = jei;
        if (started) {
            return;
        }
        started = true;
        NeoForge.EVENT_BUS.addListener(DevJeiShowroom::tick);
        EssentialCraft5.LOGGER.info("[showroom] JEI 已就绪，等进世界后开拍");
    }

    private static List<Shot> shots() {
        return List.of(
                type("magician_table", EC5JeiPlugin.MAGICIAN_TABLE),
                type("radiating_chamber", EC5JeiPlugin.RADIATING_CHAMBER),
                type("mithriline_furnace", EC5JeiPlugin.MITHRILINE_FURNACE),
                type("ore_smelting", EC5JeiPlugin.ORE_SMELTING),
                type("wind_imbue", EC5JeiPlugin.WIND_IMBUE),
                type("enchant_amplifier", EC5JeiPlugin.ENCHANT_AMPLIFIER),
                type("enchant_ascender", EC5JeiPlugin.ENCHANT_ASCENDER),
                type("cultivator", EC5JeiPlugin.CULTIVATOR),
                type("elemental_decomposer", EC5JeiPlugin.DECOMPOSER),
                new Shot("sharpness_12", jei -> jei.getRecipesGui().show(jei.getJeiHelpers().getFocusFactory().createFocus(
                        RecipeIngredientRole.OUTPUT, VanillaTypes.ITEM_STACK,
                        EnchantedBookItem.createForEnchantment(new EnchantmentInstance(Minecraft.getInstance().level.registryAccess()
                                .lookupOrThrow(Registries.ENCHANTMENT).getOrThrow(Enchantments.SHARPNESS), 12))))),
                focus("usage_mru_gem", true, "mru_gem"),
                focus("usage_magician_table", true, "magician_table"),
                focus("recipe_magical_ingot", false, "magical_ingot"));
    }

    private static Shot focus(String name, boolean usage, String item) {
        return new Shot(name, jei -> {
            ItemStack stack = new ItemStack(BuiltInRegistries.ITEM.get(EssentialCraft5.id(item)));
            IFocusFactory factory = jei.getJeiHelpers().getFocusFactory();
            List<IFocus<?>> focuses = usage
                    ? List.of(factory.createFocus(RecipeIngredientRole.INPUT, VanillaTypes.ITEM_STACK, stack),
                    factory.createFocus(RecipeIngredientRole.CATALYST, VanillaTypes.ITEM_STACK, stack))
                    : List.of(factory.createFocus(RecipeIngredientRole.OUTPUT, VanillaTypes.ITEM_STACK, stack));
            jei.getRecipesGui().show(focuses);
        });
    }

    private static Shot type(String name, RecipeType<?> type) {
        return new Shot(name, jei -> jei.getRecipesGui().showTypes(List.of(type)));
    }

    private static void tick(ClientTickEvent.Post event) {
        if (!DevShowroom.jeiStageReady()) {
            return;
        }
        Minecraft mc = Minecraft.getInstance();
        List<Shot> shots = shots();
        timer++;
        if (index < 0) {
            index = 0;
            timer = 0;
            open(shots.get(0));
            return;
        }
        if (timer < SETTLE) {
            return;
        }
        DevShowroom.shotNamed(mc, "06_jei_" + shots.get(index).name());
        index++;
        timer = 0;
        if (index >= shots.size()) {
            mc.setScreen(null);
            EssentialCraft5.LOGGER.info("[showroom] JEI 拍完 {} 张", shots.size());
            DevShowroom.jeiFinished();
            return;
        }
        open(shots.get(index));
    }

    private static void open(Shot shot) {
        try {
            shot.open().accept(runtime);
        } catch (RuntimeException e) {
            EssentialCraft5.LOGGER.warn("[showroom] JEI 打开 {} 出错：{}", shot.name(), e.toString());
        }
    }
}
