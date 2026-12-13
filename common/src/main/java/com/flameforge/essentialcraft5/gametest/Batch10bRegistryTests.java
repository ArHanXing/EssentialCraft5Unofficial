package com.flameforge.essentialcraft5.gametest;

import com.flameforge.essentialcraft5.EssentialCraft5;
import com.flameforge.essentialcraft5.blockentity.EnrichmentControllerBlockEntity;
import com.flameforge.essentialcraft5.item.EmberInlayItem;
import com.flameforge.essentialcraft5.registry.ECEffects;
import com.flameforge.essentialcraft5.registry.ECHoloDecoy;
import net.minecraft.core.Holder;
import net.minecraft.core.HolderSet;
import net.minecraft.core.Registry;
import net.minecraft.core.RegistryAccess;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.tags.TagKey;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.effect.MobEffect;
import net.minecraft.world.effect.MobEffectCategory;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.crafting.Recipe;
import net.minecraft.world.item.crafting.RecipeHolder;
import net.minecraft.world.level.block.Block;
import net.neoforged.neoforge.gametest.GameTestHolder;
import net.neoforged.neoforge.gametest.PrefixGameTestTemplate;
import net.minecraft.core.registries.BuiltInRegistries;

import java.util.HashSet;
import java.util.List;
import java.util.Optional;
import java.util.Set;
import java.util.stream.Collectors;

// 要先跑 runData，collapse_casing 标签是生成的
@GameTestHolder(EssentialCraft5.MODID)
@PrefixGameTestTemplate(false)
public final class Batch10bRegistryTests {

    private static final String EMPTY = "empty";

    private static final List<String> ITEMS = List.of("wind_horn", "ember_inlay", "holo_decoy_projector");
    private static final List<String> ENTITIES = List.of("holo_decoy");
    private static final List<String> ADVANCEMENTS = List.of("guide/essence/bred_crystal", "guide/automation/assembly_line",
            "guide/hoanna/collapse", "guide/hoanna/true_name", "guide/hologram/decoy", "guide/void_machines/ember_inlay",
            "guide/wind/wish", "guide/wind/wind_horn", "guide/wind/archmage", "guide/wind_mage/steadfast", "guide/wind_mage/deflect");
    private static final List<String> EFFECTS = List.of("corrosion", "armor_shred", "bisected", "anchored");
    private static final List<String> UNFILTERABLE = List.of("radiation", "mru_corruption", "mindfold_paradox", "anchored");
    private static final List<String> COLLAPSE_CASING = List.of("void_stone", "void_glass", "demonic_plating");

    private Batch10bRegistryTests() {
    }

    private static ResourceLocation id(String path) {
        return EssentialCraft5.id(path);
    }

    @GameTest(template = EMPTY)
    public static void batch10bRegistryNames(GameTestHelper helper) {
        MinecraftServer server = helper.getLevel().getServer();
        for (String name : ITEMS) {
            helper.assertTrue(BuiltInRegistries.ITEM.containsKey(id(name)), "物品没注册：" + name);
        }
        for (String name : ENTITIES) {
            helper.assertTrue(BuiltInRegistries.ENTITY_TYPE.containsKey(id(name)), "实体没注册：" + name);
        }
        helper.assertTrue(BuiltInRegistries.ENTITY_TYPE.get(id("holo_decoy")) == ECHoloDecoy.HOLO_DECOY.get(), "全息诱饵的实体类型对不上");
        helper.assertTrue(new HashSet<>(ADVANCEMENTS).size() == 11, "进度名单有重复");
        for (String path : ADVANCEMENTS) {
            helper.assertTrue(server.getAdvancements().get(id(path)) != null, "进度不存在：" + path);
        }
        helper.succeed();
    }

    @GameTest(template = EMPTY)
    public static void batch10bRecipes(GameTestHelper helper) {
        ServerLevel level = helper.getLevel();
        RegistryAccess access = level.registryAccess();
        Item horn = BuiltInRegistries.ITEM.get(id("wind_horn"));
        Item projector = BuiltInRegistries.ITEM.get(id("holo_decoy_projector"));
        Item inlay = BuiltInRegistries.ITEM.get(id("ember_inlay"));
        boolean hornFound = false;
        boolean projectorFound = false;
        int inlayRecipes = 0;
        Set<EmberInlayItem.Pair> pairs = new HashSet<>();
        for (RecipeHolder<?> holder : level.getRecipeManager().getRecipes()) {
            Recipe<?> recipe = holder.value();
            ItemStack result = recipe.getResultItem(access);
            if (result.isEmpty()) {
                continue;
            }
            hornFound |= result.is(horn);
            projectorFound |= result.is(projector);
            if (result.is(inlay)) {
                inlayRecipes++;
                Optional<EmberInlayItem.Pair> pair = EmberInlayItem.embers(result);
                helper.assertTrue(pair.isPresent(), "嵌片配方的产物没有写余烬：" + holder.id());
                pairs.add(pair.get());
            }
        }
        helper.assertTrue(hornFound, "找不到产出风之号角的配方");
        helper.assertTrue(projectorFound, "找不到产出全息诱饵投影仪的配方");
        List<EmberInlayItem.Pair> craftable = EmberInlayItem.craftablePairs();
        helper.assertTrue(craftable.size() == 14, "能做成嵌片的应是 14 对，实际 " + craftable.size());
        helper.assertTrue(inlayRecipes == 14, "嵌片配方应是 14 张，实际 " + inlayRecipes);
        helper.assertTrue(pairs.equals(new HashSet<>(craftable)), "嵌片配方的余烬对和能做的对不上：" + pairs);
        helper.succeed();
    }

    @GameTest(template = EMPTY)
    public static void batch10bEffectsAndTags(GameTestHelper helper) {
        for (String name : EFFECTS) {
            MobEffect effect = BuiltInRegistries.MOB_EFFECT.get(id(name));
            helper.assertTrue(effect != null && BuiltInRegistries.MOB_EFFECT.containsKey(id(name)), "效果没注册：" + name);
            helper.assertTrue(effect.getCategory() == MobEffectCategory.HARMFUL, "应是负面效果：" + name);
        }
        helper.assertTrue(ECEffects.CORROSION.get() == BuiltInRegistries.MOB_EFFECT.get(id("corrosion")), "腐蚀的常量对不上");
        Set<MobEffect> unfilterable = members(BuiltInRegistries.MOB_EFFECT, ECEffects.UNFILTERABLE);
        for (String name : UNFILTERABLE) {
            helper.assertTrue(unfilterable.contains(BuiltInRegistries.MOB_EFFECT.get(id(name))), "unfilterable 里没有：" + name);
        }
        helper.assertTrue(unfilterable.size() == UNFILTERABLE.size(), "unfilterable 应正好 " + UNFILTERABLE.size() + " 个，实际 " + unfilterable.size());
        helper.assertFalse(unfilterable.contains(ECEffects.CORROSION.get()), "腐蚀不该在 unfilterable 里");
        helper.assertTrue(EntityType.WARDEN.is(ECHoloDecoy.DECOY_IMMUNE), "监守者应在 decoy_immune 里");
        helper.assertFalse(EntityType.ZOMBIE.is(ECHoloDecoy.DECOY_IMMUNE), "僵尸不该在 decoy_immune 里");
        Set<Block> casing = members(BuiltInRegistries.BLOCK, EnrichmentControllerBlockEntity.COLLAPSE_CASING);
        for (String name : COLLAPSE_CASING) {
            Block block = BuiltInRegistries.BLOCK.get(id(name));
            helper.assertTrue(block != null && casing.contains(block), "collapse_casing 里没有（先跑 runData）：" + name);
        }
        helper.succeed();
    }

    private static <T> Set<T> members(Registry<T> registry, TagKey<T> tag) {
        return registry.getTag(tag).stream().flatMap(HolderSet::stream).map(Holder::value).collect(Collectors.toSet());
    }
}
